package com.taxos.office;

import com.taxos.audit.AuditService;
import com.taxos.identity.AuthPrincipal;
import com.taxos.identity.SecretCrypto;
import java.time.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** M2 client & office core. ADMIN full access; STAFF only via CLIENT resource grants.
 *  Mutations write audit + transactional outbox in the same transaction; client
 *  creation honours Idempotency-Key. Registration identifiers: keyed HMAC lookup + AES-GCM
 *  ciphertext + last4 (see RegistrationIdentifiers); never returned in full. */
@RestController
@Transactional
public class OfficeController {
  private final Office.ClientRepository clients; private final Office.BusinessRepository businesses;
  private final Office.ContactRepository contacts; private final Office.RegistrationRepository registrations;
  private final Office.TaskRepository tasks; private final Office.OutboxRepository outbox;
  private final Office.IdempotencyRepository idem; private final AuditService audit;
  private final JdbcTemplate jdbc; private final RegistrationIdentifiers identifiers;
  OfficeController(Office.ClientRepository c,Office.BusinessRepository b,Office.ContactRepository ct,
      Office.RegistrationRepository r,Office.TaskRepository t,Office.OutboxRepository o,
      Office.IdempotencyRepository i,AuditService a,JdbcTemplate j,RegistrationIdentifiers ri){
    clients=c;businesses=b;contacts=ct;registrations=r;tasks=t;outbox=o;idem=i;audit=a;jdbc=j;identifiers=ri;}

  static String normalize(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
  private boolean canRead(AuthPrincipal p,UUID clientId){
    if(p.isAdmin()) return true;
    Integer n=jdbc.queryForObject("SELECT count(*) FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=? AND permission IN ('READ','WRITE')",
      Integer.class,p.userId(),clientId);
    return n!=null&&n>0;
  }
  private boolean canWrite(AuthPrincipal p,UUID clientId){
    if(p.isAdmin()) return true;
    Integer n=jdbc.queryForObject("SELECT count(*) FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=? AND permission='WRITE'",
      Integer.class,p.userId(),clientId);
    return n!=null&&n>0;
  }
  private boolean canAccess(AuthPrincipal p,UUID clientId){ return canRead(p,clientId); }
  private void emit(String agg,UUID id,String type){
    Office.OutboxEvent e=new Office.OutboxEvent(); e.id=UUID.randomUUID(); e.aggregateType=agg;
    e.aggregateId=id; e.eventType=type; e.payload="{}"; e.status="PENDING"; e.createdAt=Instant.now();
    outbox.save(e);
  }
  private static ResponseEntity<?> forbidden(){return ResponseEntity.status(403).body(Map.of("error","forbidden"));}
  /** Constraint violations (unknown user/assignee, duplicate username, concurrent duplicate
   *  registration) are client errors, not authentication failures; never echo DB details. */
  @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
  ResponseEntity<?> conflict(){return ResponseEntity.status(409).body(Map.of("error","conflict"));}

  public record ClientReq(String displayName,String clientType,Boolean confirmDuplicate){}
  @PostMapping("/api/clients")
  public ResponseEntity<?> createClient(Authentication auth,@RequestBody ClientReq req,
      @RequestHeader(value="Idempotency-Key",required=false) String idemKey){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(req.displayName()==null||req.displayName().isBlank()||req.displayName().length()>200)
      return ResponseEntity.badRequest().body(Map.of("error","displayName_invalid"));
    if(req.clientType()!=null&&!Set.of("INDIVIDUAL","BUSINESS","TRUST","OTHER").contains(req.clientType()))
      return ResponseEntity.badRequest().body(Map.of("error","clientType_invalid"));
    String reqHash=SecretCrypto.hashToken(normalize(req.displayName())+"|"+req.clientType());
    // Existing idempotency key first (read-only): replay/conflict before duplicate detection.
    if(idemKey!=null&&!idemKey.isBlank()){
      if(idemKey.length()>128) return ResponseEntity.badRequest().body(Map.of("error","idempotency_key_invalid"));
      var priorRows=jdbc.queryForList("SELECT request_hash,response_ref FROM idempotency_key WHERE actor_id=? AND idem_key=?",p.userId(),idemKey);
      if(!priorRows.isEmpty()){
        var prior=priorRows.get(0);
        if(!reqHash.equals(prior.get("request_hash")))
          return ResponseEntity.status(409).body(Map.of("error","idempotency_conflict"));
        UUID priorId=(UUID)prior.get("response_ref");
        if(clients.findById(priorId).isEmpty()||!canRead(p,priorId)) return forbidden();
        return ResponseEntity.ok(Map.of("id",priorId,"idempotentReplay",true));
      }
    }
    String norm=normalize(req.displayName());
    var dupes=clients.findByNormalizedName(norm).stream().filter(c->canRead(p,c.id)).toList();
    if(!dupes.isEmpty()&&!Boolean.TRUE.equals(req.confirmDuplicate())){
      return ResponseEntity.status(409).body(Map.of("error","duplicate_candidate",
        "candidates",dupes.stream().map(c->Map.of("id",c.id,"displayName",c.displayName)).toList()));
    }
    UUID claimedClientId=UUID.randomUUID();
    if(idemKey!=null&&!idemKey.isBlank()){
      if(idemKey.length()>128) return ResponseEntity.badRequest().body(Map.of("error","idempotency_key_invalid"));
      int claimed=jdbc.update("INSERT INTO idempotency_key(actor_id,idem_key,request_hash,response_ref) VALUES (?,?,?,?) ON CONFLICT (actor_id,idem_key) DO NOTHING",
        p.userId(),idemKey,reqHash,claimedClientId);
      if(claimed==0){
        var prior=jdbc.queryForMap("SELECT request_hash,response_ref FROM idempotency_key WHERE actor_id=? AND idem_key=?",p.userId(),idemKey);
        if(!reqHash.equals(prior.get("request_hash")))
          return ResponseEntity.status(409).body(Map.of("error","idempotency_conflict"));
        UUID priorId=(UUID)prior.get("response_ref");
        if(clients.findById(priorId).isEmpty()||!canRead(p,priorId)) return forbidden();
        return ResponseEntity.ok(Map.of("id",priorId,"idempotentReplay",true));
      }
    }
    Office.Client c=new Office.Client(); c.id=claimedClientId; c.displayName=req.displayName().trim();
    c.normalizedName=norm; c.clientType=req.clientType()==null?"INDIVIDUAL":req.clientType();
    c.status="ACTIVE"; c.synthetic=true; c.createdAt=Instant.now(); c.updatedAt=Instant.now();
    clients.save(c);
    // Creation policy: creator is auto-assigned WRITE; Admin manages further grants.
    jdbc.update("INSERT INTO resource_grant(id,user_id,resource_type,resource_id,permission) VALUES (?,?, 'CLIENT',?,'WRITE') ON CONFLICT DO NOTHING",
      UUID.randomUUID(),p.userId(),c.id);
    audit.record(p.userId(),"CLIENT_CREATE","SUCCESS",c.id.toString());
    emit("CLIENT",c.id,"CLIENT_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",c.id,"displayName",c.displayName,"synthetic",true));
  }

  @GetMapping("/api/clients")
  public ResponseEntity<?> listClients(Authentication auth,@RequestParam(defaultValue="") String q,
      @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    int limit=Math.min(Math.max(size,1),200); int offset=Math.max(page,0)*limit;
    String like="%"+normalize(q)+"%";
    var rows=p.isAdmin()
      ? jdbc.queryForList("SELECT id,display_name,client_type,status,synthetic FROM client WHERE normalized_name LIKE ? AND status<>'ARCHIVED' ORDER BY display_name LIMIT ? OFFSET ?",like,limit,offset)
      : jdbc.queryForList("SELECT DISTINCT c.id,c.display_name,c.client_type,c.status,c.synthetic FROM client c JOIN resource_grant g ON g.resource_id=c.id AND g.resource_type='CLIENT' AND g.user_id=? WHERE c.normalized_name LIKE ? AND c.status<>'ARCHIVED' ORDER BY c.display_name LIMIT ? OFFSET ?",p.userId(),like,limit,offset);
    return ResponseEntity.ok(rows.stream().map(r->Map.of("id",String.valueOf(r.get("id")),
      "displayName",String.valueOf(r.get("display_name")),"clientType",String.valueOf(r.get("client_type")),
      "status",String.valueOf(r.get("status")),"synthetic",r.get("synthetic"))).toList());
  }

  @GetMapping("/api/clients/{id}")
  public ResponseEntity<?> getClient(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var c=clients.findById(id); if(c.isEmpty()) return ResponseEntity.notFound().build();
    if(!canAccess(p,id)){audit.record(p.userId(),"CLIENT_ACCESS","DENIED",id.toString());return forbidden();}
    return ResponseEntity.ok(Map.of("id",c.get().id,"displayName",c.get().displayName,
      "businesses",businesses.findByClientId(id).stream().filter(b->!"ARCHIVED".equals(b.status)).map(b->Map.of("id",b.id,"legalName",b.legalName)).toList(),
      "contacts",contacts.findByClientId(id).stream().filter(ct->!"ARCHIVED".equals(ct.status)).map(ct->Map.of("id",ct.id,"name",ct.name)).toList(),
      "access",canWrite(p,id)?"WRITE":"READ"));
  }

  public record BusinessReq(String legalName,String tradeName){}
  @PostMapping("/api/clients/{id}/businesses")
  public ResponseEntity<?> addBusiness(Authentication auth,@PathVariable UUID id,@RequestBody BusinessReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(clients.findById(id).isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,id)) return forbidden();
    if(req.legalName()==null||req.legalName().isBlank()||req.legalName().length()>200)
      return ResponseEntity.badRequest().body(Map.of("error","legalName_invalid"));
    Office.Business b=new Office.Business(); b.id=UUID.randomUUID(); b.clientId=id;
    b.legalName=req.legalName(); b.tradeName=req.tradeName(); b.status="ACTIVE"; b.synthetic=true;
    b.createdAt=Instant.now(); businesses.save(b);
    audit.record(p.userId(),"BUSINESS_CREATE","SUCCESS",b.id.toString()); emit("BUSINESS",b.id,"BUSINESS_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",b.id,"legalName",b.legalName));
  }

  public record ContactReq(String name,String email,String phone,Boolean primary){}
  @PostMapping("/api/clients/{id}/contacts")
  public ResponseEntity<?> addContact(Authentication auth,@PathVariable UUID id,@RequestBody ContactReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(clients.findById(id).isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,id)) return forbidden();
    if(req.name()==null||req.name().isBlank()||req.name().length()>200)
      return ResponseEntity.badRequest().body(Map.of("error","name_invalid"));
    Office.Contact ct=new Office.Contact(); ct.id=UUID.randomUUID(); ct.clientId=id; ct.name=req.name();
    ct.email=req.email(); ct.phone=req.phone(); ct.isPrimary=Boolean.TRUE.equals(req.primary());
    ct.synthetic=true; ct.status="ACTIVE"; ct.createdAt=Instant.now(); contacts.save(ct);
    audit.record(p.userId(),"CONTACT_CREATE","SUCCESS",ct.id.toString()); emit("CONTACT",ct.id,"CONTACT_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",ct.id,"name",ct.name));
  }

  public record RegistrationReq(String regType,String identifier){}
  @PostMapping("/api/businesses/{id}/registrations")
  public ResponseEntity<?> addRegistration(Authentication auth,@PathVariable UUID id,@RequestBody RegistrationReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var b=businesses.findById(id); if(b.isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,b.get().clientId)) return forbidden();
    if(req.regType()==null||!Set.of("GSTIN","PAN","TAN","IEC","OTHER").contains(req.regType()))
      return ResponseEntity.badRequest().body(Map.of("error","regType_invalid"));
    if(req.identifier()==null||req.identifier().length()>64)
      return ResponseEntity.badRequest().body(Map.of("error","identifier_required"));
    String ident=RegistrationIdentifiers.normalize(req.identifier());
    String formatError=RegistrationIdentifiers.validate(req.regType(),ident);
    if(formatError!=null) return ResponseEntity.badRequest().body(Map.of("error",formatError));
    Office.Registration r=new Office.Registration(); r.id=UUID.randomUUID(); r.businessId=id;
    r.regType=req.regType(); r.identifierLookup=identifiers.lookup(r.regType,ident);
    r.identifierCiphertext=identifiers.encrypt(r.regType,ident); r.keyVersion=(short)RegistrationIdentifiers.KEY_VERSION;
    r.identifierLast4=ident.substring(ident.length()-4);
    r.status="ACTIVE"; r.synthetic=true; r.createdAt=Instant.now();
    // One ACTIVE registration per identifier office-wide. The answer never says where the
    // existing one sits; the attempt is audited with the holding client for the Admin to review.
    var holders=jdbc.queryForList("SELECT b.client_id FROM registration r JOIN business b ON b.id=r.business_id "
      +"WHERE r.reg_type=? AND r.identifier_lookup=? AND r.status='ACTIVE'",r.regType,r.identifierLookup);
    if(!holders.isEmpty()){
      UUID holder=(UUID)holders.get(0).get("client_id");
      if(!p.isAdmin()&&!canRead(p,holder))
        audit.record(p.userId(),"REGISTRATION_DUPLICATE_HIDDEN_CLIENT","DENIED",holder.toString());
      return ResponseEntity.status(409).body(Map.of("error","duplicate_registration"));
    }
    registrations.saveAndFlush(r);
    audit.record(p.userId(),"REGISTRATION_CREATE","SUCCESS",r.id.toString()); emit("REGISTRATION",r.id,"REGISTRATION_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",r.id,"regType",r.regType,"identifierLast4",r.identifierLast4));
  }

  public record TaskReq(String title,UUID clientId,UUID assigneeId,String priority,LocalDate dueDate){}
  @PostMapping("/api/tasks")
  public ResponseEntity<?> createTask(Authentication auth,@RequestBody TaskReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(req.clientId()!=null&&!canWrite(p,req.clientId())) return forbidden();
    if(req.title()==null||req.title().isBlank()||req.title().length()>300)
      return ResponseEntity.badRequest().body(Map.of("error","title_invalid"));
    if(req.priority()!=null&&!Set.of("LOW","NORMAL","HIGH","URGENT").contains(req.priority()))
      return ResponseEntity.badRequest().body(Map.of("error","priority_invalid"));
    // Staff may only assign to themselves; Admin may assign to any existing user.
    if(!p.isAdmin()&&req.assigneeId()!=null&&!req.assigneeId().equals(p.userId())) return forbidden();
    Office.OfficeTask t=new Office.OfficeTask(); t.id=UUID.randomUUID(); t.title=req.title();
    t.clientId=req.clientId(); t.assigneeId=req.assigneeId()==null?p.userId():req.assigneeId();
    t.status="OPEN"; t.priority=req.priority()==null?"NORMAL":req.priority(); t.dueDate=req.dueDate();
    t.createdAt=Instant.now(); t.updatedAt=Instant.now(); tasks.save(t);
    audit.record(p.userId(),"TASK_CREATE","SUCCESS",t.id.toString()); emit("TASK",t.id,"TASK_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",t.id,"title",t.title,"status",t.status));
  }

  @GetMapping("/api/tasks")
  public ResponseEntity<?> myTasks(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var list=(p.isAdmin()?tasks.findAll():tasks.findByAssigneeId(p.userId())).stream()
      .filter(t->t.clientId==null||canRead(p,t.clientId))
      .map(t->Map.of("id",t.id,"title",t.title,"status",t.status,"priority",t.priority,
        "assigneeId",String.valueOf(t.assigneeId),"dueDate",String.valueOf(t.dueDate),
        "clientId",String.valueOf(t.clientId))).toList();
    return ResponseEntity.ok(list);
  }

  @PostMapping("/api/tasks/{id}/complete")
  public ResponseEntity<?> completeTask(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var t=tasks.findById(id); if(t.isEmpty()) return ResponseEntity.notFound().build();
    if(!p.isAdmin()&&!p.userId().equals(t.get().assigneeId)) return forbidden();
    if(t.get().clientId!=null&&!canWrite(p,t.get().clientId)) return forbidden();
    if("DONE".equals(t.get().status)) return ResponseEntity.ok(Map.of("id",id,"status","DONE","idempotentReplay",true));
    t.get().status="DONE"; t.get().updatedAt=Instant.now(); tasks.save(t.get());
    audit.record(p.userId(),"TASK_COMPLETE","SUCCESS",id.toString()); emit("TASK",id,"TASK_COMPLETED");
    return ResponseEntity.ok(Map.of("id",id,"status","DONE"));
  }

  @GetMapping("/api/dashboard")
  public ResponseEntity<?> dashboard(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    Long clientCount=p.isAdmin()
      ? jdbc.queryForObject("SELECT count(*) FROM client WHERE status<>'ARCHIVED'",Long.class)
      : jdbc.queryForObject("SELECT count(DISTINCT c.id) FROM client c JOIN resource_grant g ON g.resource_id=c.id AND g.resource_type='CLIENT' AND g.user_id=? WHERE c.status<>'ARCHIVED'",Long.class,p.userId());
    Long open=p.isAdmin()?tasks.countByStatus("OPEN")
      : jdbc.queryForObject("SELECT count(*) FROM office_task t WHERE t.assignee_id=? AND t.status='OPEN' AND (t.client_id IS NULL OR EXISTS (SELECT 1 FROM resource_grant g WHERE g.user_id=? AND g.resource_type='CLIENT' AND g.resource_id=t.client_id))",Long.class,p.userId(),p.userId());
    Long done=p.isAdmin()?tasks.countByStatus("DONE")
      : jdbc.queryForObject("SELECT count(*) FROM office_task t WHERE t.assignee_id=? AND t.status='DONE' AND (t.client_id IS NULL OR EXISTS (SELECT 1 FROM resource_grant g WHERE g.user_id=? AND g.resource_type='CLIENT' AND g.resource_id=t.client_id))",Long.class,p.userId(),p.userId());
    return ResponseEntity.ok(Map.of("role",p.role(),"clients",clientCount,"openTasks",open,"doneTasks",done));
  }

  @GetMapping("/api/staff")
  public ResponseEntity<?> staff(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    var rows=jdbc.queryForList("SELECT id,username,role,enabled FROM app_user ORDER BY username");
    return ResponseEntity.ok(rows.stream().map(r->Map.of("id",String.valueOf(r.get("id")),
      "username",String.valueOf(r.get("username")),"role",String.valueOf(r.get("role")),
      "enabled",r.get("enabled"))).toList());
  }

  public record ClientUpdate(String displayName,String status){}
  @PatchMapping("/api/clients/{id}")
  public ResponseEntity<?> updateClient(Authentication auth,@PathVariable UUID id,@RequestBody ClientUpdate req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var c=clients.findById(id); if(c.isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,id)) return forbidden();
    if(req.displayName()!=null&&(req.displayName().isBlank()||req.displayName().length()>200))
      return ResponseEntity.badRequest().body(Map.of("error","displayName_invalid"));
    if(req.status()!=null&&!Set.of("ACTIVE","ARCHIVED").contains(req.status()))
      return ResponseEntity.badRequest().body(Map.of("error","status_invalid"));
    if(req.displayName()!=null){ c.get().displayName=req.displayName().trim();
      c.get().normalizedName=normalize(req.displayName()); }
    if(req.status()!=null) c.get().status=req.status();
    c.get().updatedAt=Instant.now(); clients.save(c.get());
    audit.record(p.userId(),"CLIENT_UPDATE","SUCCESS",id.toString()); emit("CLIENT",id,"CLIENT_UPDATED");
    return ResponseEntity.ok(Map.of("id",id,"status",c.get().status));
  }
  @DeleteMapping("/api/clients/{id}")
  public ResponseEntity<?> archiveClient(Authentication auth,@PathVariable UUID id){
    return updateClient(auth,id,new ClientUpdate(null,"ARCHIVED"));
  }
  @PatchMapping("/api/tasks/{id}")
  public ResponseEntity<?> updateTask(Authentication auth,@PathVariable UUID id,@RequestBody TaskReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var t=tasks.findById(id); if(t.isEmpty()) return ResponseEntity.notFound().build();
    if(!p.isAdmin()&&!p.userId().equals(t.get().assigneeId)) return forbidden();
    if(t.get().clientId!=null&&!canWrite(p,t.get().clientId)) return forbidden();
    if(req.priority()!=null&&!Set.of("LOW","NORMAL","HIGH","URGENT").contains(req.priority()))
      return ResponseEntity.badRequest().body(Map.of("error","priority_invalid"));
    if(req.title()!=null) t.get().title=req.title();
    if(req.priority()!=null) t.get().priority=req.priority();
    if(req.dueDate()!=null) t.get().dueDate=req.dueDate();
    t.get().updatedAt=Instant.now(); tasks.save(t.get());
    audit.record(p.userId(),"TASK_UPDATE","SUCCESS",id.toString()); emit("TASK",id,"TASK_UPDATED");
    return ResponseEntity.ok(Map.of("id",id,"status",t.get().status));
  }
  @DeleteMapping("/api/tasks/{id}")
  public ResponseEntity<?> archiveTask(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var t=tasks.findById(id); if(t.isEmpty()) return ResponseEntity.notFound().build();
    if(!p.isAdmin()&&!p.userId().equals(t.get().assigneeId)) return forbidden();
    if(t.get().clientId!=null&&!canWrite(p,t.get().clientId)) return forbidden();
    t.get().status="ARCHIVED"; t.get().updatedAt=Instant.now(); tasks.save(t.get());
    audit.record(p.userId(),"TASK_ARCHIVE","SUCCESS",id.toString()); emit("TASK",id,"TASK_ARCHIVED");
    return ResponseEntity.ok(Map.of("id",id,"status","ARCHIVED"));
  }
  public record GrantReq(UUID userId,String permission){}
  @PostMapping("/api/admin/clients/{id}/grants")
  public ResponseEntity<?> grant(Authentication auth,@PathVariable UUID id,@RequestBody GrantReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    if(req.permission()==null||!Set.of("READ","WRITE").contains(req.permission()))
      return ResponseEntity.badRequest().body(Map.of("error","permission_invalid"));
    jdbc.update("INSERT INTO resource_grant(id,user_id,resource_type,resource_id,permission) VALUES (?,?, 'CLIENT',?,?) ON CONFLICT DO NOTHING",
      UUID.randomUUID(),req.userId(),id,req.permission());
    audit.record(p.userId(),"GRANT_CREATE","SUCCESS",id+":"+req.userId()+":"+req.permission());
    emit("CLIENT",id,"GRANT_CREATED");
    return ResponseEntity.status(201).body(Map.of("clientId",id,"userId",req.userId(),"permission",req.permission()));
  }
  @DeleteMapping("/api/admin/clients/{id}/grants/{userId}")
  public ResponseEntity<?> revokeGrant(Authentication auth,@PathVariable UUID id,@PathVariable UUID userId,
      @RequestParam(required=false) String permission){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    if(permission==null) jdbc.update("DELETE FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=?",userId,id);
    else jdbc.update("DELETE FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=? AND permission=?",userId,id,permission);
    audit.record(p.userId(),"GRANT_REVOKE","SUCCESS",id+":"+userId);
    emit("CLIENT",id,"GRANT_REVOKED");
    return ResponseEntity.ok(Map.of("clientId",id,"userId",userId,"revoked",true));
  }
  @GetMapping("/api/admin/clients/{id}/grants")
  public ResponseEntity<?> listGrants(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    var rows=jdbc.queryForList("SELECT user_id,permission FROM resource_grant WHERE resource_type='CLIENT' AND resource_id=?",id);
    return ResponseEntity.ok(rows.stream().map(r->Map.of("userId",String.valueOf(r.get("user_id")),
      "permission",String.valueOf(r.get("permission")))).toList());
  }

  @PatchMapping("/api/businesses/{id}")
  public ResponseEntity<?> updateBusiness(Authentication auth,@PathVariable UUID id,@RequestBody BusinessReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var b=businesses.findById(id); if(b.isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,b.get().clientId)) return forbidden();
    if(req.legalName()!=null&&(req.legalName().isBlank()||req.legalName().length()>200))
      return ResponseEntity.badRequest().body(Map.of("error","legalName_invalid"));
    if(req.legalName()!=null) b.get().legalName=req.legalName();
    if(req.tradeName()!=null) b.get().tradeName=req.tradeName();
    businesses.save(b.get()); audit.record(p.userId(),"BUSINESS_UPDATE","SUCCESS",id.toString());
    emit("BUSINESS",id,"BUSINESS_UPDATED");
    return ResponseEntity.ok(Map.of("id",id,"legalName",b.get().legalName));
  }
  @DeleteMapping("/api/businesses/{id}")
  public ResponseEntity<?> archiveBusiness(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var b=businesses.findById(id); if(b.isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,b.get().clientId)) return forbidden();
    b.get().status="ARCHIVED"; businesses.save(b.get());
    audit.record(p.userId(),"BUSINESS_ARCHIVE","SUCCESS",id.toString()); emit("BUSINESS",id,"BUSINESS_ARCHIVED");
    return ResponseEntity.ok(Map.of("id",id,"status","ARCHIVED"));
  }
  @PatchMapping("/api/contacts/{id}")
  public ResponseEntity<?> updateContact(Authentication auth,@PathVariable UUID id,@RequestBody ContactReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var ct=contacts.findById(id); if(ct.isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,ct.get().clientId)) return forbidden();
    if(req.name()!=null&&(req.name().isBlank()||req.name().length()>200))
      return ResponseEntity.badRequest().body(Map.of("error","name_invalid"));
    if(req.name()!=null) ct.get().name=req.name();
    if(req.email()!=null) ct.get().email=req.email();
    if(req.phone()!=null) ct.get().phone=req.phone();
    contacts.save(ct.get()); audit.record(p.userId(),"CONTACT_UPDATE","SUCCESS",id.toString());
    emit("CONTACT",id,"CONTACT_UPDATED");
    return ResponseEntity.ok(Map.of("id",id,"name",ct.get().name));
  }
  @DeleteMapping("/api/registrations/{id}")
  public ResponseEntity<?> archiveRegistration(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var r=registrations.findById(id); if(r.isEmpty()) return ResponseEntity.notFound().build();
    var b=businesses.findById(r.get().businessId);
    if(b.isEmpty()||!canWrite(p,b.get().clientId)) return forbidden();
    r.get().status="ARCHIVED"; registrations.save(r.get());
    audit.record(p.userId(),"REGISTRATION_ARCHIVE","SUCCESS",id.toString());
    emit("REGISTRATION",id,"REGISTRATION_ARCHIVED");
    return ResponseEntity.ok(Map.of("id",id,"status","ARCHIVED"));
  }
  public record StaffReq(String username,String password,String role){}
  @PostMapping("/api/admin/staff")
  public ResponseEntity<?> createStaff(Authentication auth,@RequestBody StaffReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    if(req.username()==null||req.username().isBlank()||req.password()==null||req.password().length()<12
        ||req.role()==null||!Set.of("ADMIN","STAFF").contains(req.role()))
      return ResponseEntity.badRequest().body(Map.of("error","staff_invalid"));
    UUID id=UUID.randomUUID();
    jdbc.update("INSERT INTO app_user(id,username,password_hash,role) VALUES (?,?,?,?)",
      id,req.username(),new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12).encode(req.password()),req.role());
    audit.record(p.userId(),"STAFF_CREATE","SUCCESS",id.toString()); emit("STAFF",id,"STAFF_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",id,"username",req.username(),"role",req.role()));
  }
  @PostMapping("/api/admin/staff/{id}/disable")
  public ResponseEntity<?> disableStaff(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    if(p.userId().equals(id))
      return ResponseEntity.status(409).body(Map.of("error","cannot_disable_self"));
    jdbc.execute("SELECT pg_advisory_xact_lock(727002)");
    var target=jdbc.queryForList("SELECT role,enabled FROM app_user WHERE id=?",id);
    if(target.isEmpty()) return ResponseEntity.notFound().build();
    if("ADMIN".equals(target.get(0).get("role"))&&Boolean.TRUE.equals(target.get(0).get("enabled"))){
      Long admins=jdbc.queryForObject("SELECT count(*) FROM app_user WHERE role='ADMIN' AND enabled=TRUE",Long.class);
      if(admins!=null&&admins<=1)
        return ResponseEntity.status(409).body(Map.of("error","last_active_admin"));
    }
    jdbc.update("UPDATE app_user SET enabled=FALSE WHERE id=?",id);
    jdbc.update("UPDATE user_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",id);
    audit.record(p.userId(),"STAFF_DISABLE","SUCCESS",id.toString()); emit("STAFF",id,"STAFF_DISABLED");
    return ResponseEntity.ok(Map.of("id",id,"enabled",false));
  }

  @GetMapping("/api/businesses/{id}/registrations")
  public ResponseEntity<?> listRegistrations(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var b=businesses.findById(id); if(b.isEmpty()) return ResponseEntity.notFound().build();
    if(!canRead(p,b.get().clientId)) return forbidden();
    return ResponseEntity.ok(registrations.findByBusinessId(id).stream()
      .map(r->Map.of("id",r.id,"regType",r.regType,"identifierLast4",String.valueOf(r.identifierLast4),"status",r.status)).toList());
  }
  @DeleteMapping("/api/contacts/{id}")
  public ResponseEntity<?> archiveContact(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var ct=contacts.findById(id); if(ct.isEmpty()) return ResponseEntity.notFound().build();
    if(!canWrite(p,ct.get().clientId)) return forbidden();
    ct.get().status="ARCHIVED"; contacts.save(ct.get());
    audit.record(p.userId(),"CONTACT_ARCHIVE","SUCCESS",id.toString()); emit("CONTACT",id,"CONTACT_ARCHIVED");
    return ResponseEntity.ok(Map.of("id",id,"archived",true));
  }
}
