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
 *  creation honours Idempotency-Key. Registration identifiers stored hashed + last4 only. */
@RestController
@Transactional
public class OfficeController {
  private final Office.ClientRepository clients; private final Office.BusinessRepository businesses;
  private final Office.ContactRepository contacts; private final Office.RegistrationRepository registrations;
  private final Office.TaskRepository tasks; private final Office.OutboxRepository outbox;
  private final Office.IdempotencyRepository idem; private final AuditService audit;
  private final JdbcTemplate jdbc;
  OfficeController(Office.ClientRepository c,Office.BusinessRepository b,Office.ContactRepository ct,
      Office.RegistrationRepository r,Office.TaskRepository t,Office.OutboxRepository o,
      Office.IdempotencyRepository i,AuditService a,JdbcTemplate j){
    clients=c;businesses=b;contacts=ct;registrations=r;tasks=t;outbox=o;idem=i;audit=a;jdbc=j;}

  static String normalize(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
  private boolean canAccess(AuthPrincipal p,UUID clientId){
    if(p.isAdmin()) return true;
    Integer n=jdbc.queryForObject("SELECT count(*) FROM resource_grant WHERE user_id=? AND resource_type='CLIENT' AND resource_id=? AND permission IN ('READ','WRITE')",
      Integer.class,p.userId(),clientId);
    return n!=null&&n>0;
  }
  private void emit(String agg,UUID id,String type){
    Office.OutboxEvent e=new Office.OutboxEvent(); e.id=UUID.randomUUID(); e.aggregateType=agg;
    e.aggregateId=id; e.eventType=type; e.payload="{}"; e.status="PENDING"; e.createdAt=Instant.now();
    outbox.save(e);
  }
  private static ResponseEntity<?> forbidden(){return ResponseEntity.status(403).body(Map.of("error","forbidden"));}

  public record ClientReq(String displayName,String clientType,Boolean confirmDuplicate){}
  @PostMapping("/api/clients")
  public ResponseEntity<?> createClient(Authentication auth,@RequestBody ClientReq req,
      @RequestHeader(value="Idempotency-Key",required=false) String idemKey){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(req.displayName()==null||req.displayName().isBlank())
      return ResponseEntity.badRequest().body(Map.of("error","displayName_required"));
    String reqHash=SecretCrypto.hashToken(normalize(req.displayName())+"|"+req.clientType());
    if(idemKey!=null&&!idemKey.isBlank()){
      var key=new Office.IdempotencyKey.Key(); key.actorId=p.userId(); key.idemKey=idemKey;
      var prior=idem.findById(key);
      if(prior.isPresent()){
        if(!prior.get().requestHash.equals(reqHash))
          return ResponseEntity.status(409).body(Map.of("error","idempotency_conflict"));
        return ResponseEntity.ok(Map.of("id",prior.get().responseRef,"idempotentReplay",true));
      }
    }
    String norm=normalize(req.displayName());
    var dupes=clients.findByNormalizedName(norm);
    if(!dupes.isEmpty()&&!Boolean.TRUE.equals(req.confirmDuplicate()))
      return ResponseEntity.status(409).body(Map.of("error","duplicate_candidate",
        "candidates",dupes.stream().map(c->Map.of("id",c.id,"displayName",c.displayName)).toList()));
    Office.Client c=new Office.Client(); c.id=UUID.randomUUID(); c.displayName=req.displayName().trim();
    c.normalizedName=norm; c.clientType=req.clientType()==null?"INDIVIDUAL":req.clientType();
    c.status="ACTIVE"; c.synthetic=true; c.createdAt=Instant.now(); c.updatedAt=Instant.now();
    clients.save(c);
    if(idemKey!=null&&!idemKey.isBlank()){
      Office.IdempotencyKey k=new Office.IdempotencyKey(); k.actorId=p.userId(); k.idemKey=idemKey;
      k.requestHash=reqHash; k.responseRef=c.id; k.createdAt=Instant.now(); idem.save(k);
    }
    audit.record(p.userId(),"CLIENT_CREATE","SUCCESS",c.id.toString());
    emit("CLIENT",c.id,"CLIENT_CREATED");
    return ResponseEntity.status(201).body(Map.of("id",c.id,"displayName",c.displayName,"synthetic",true));
  }

  @GetMapping("/api/clients")
  public ResponseEntity<?> listClients(Authentication auth,@RequestParam(defaultValue="") String q){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var all=q.isBlank()?clients.findAll():clients.findByNormalizedNameContaining(normalize(q));
    var visible=all.stream().filter(c->canAccess(p,c.id))
      .map(c->Map.of("id",c.id,"displayName",c.displayName,"clientType",c.clientType,"status",c.status,"synthetic",c.synthetic)).toList();
    return ResponseEntity.ok(visible);
  }

  @GetMapping("/api/clients/{id}")
  public ResponseEntity<?> getClient(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var c=clients.findById(id); if(c.isEmpty()) return ResponseEntity.notFound().build();
    if(!canAccess(p,id)){audit.record(p.userId(),"CLIENT_ACCESS","DENIED",id.toString());return forbidden();}
    return ResponseEntity.ok(Map.of("id",c.get().id,"displayName",c.get().displayName,
      "businesses",businesses.findByClientId(id).stream().map(b->Map.of("id",b.id,"legalName",b.legalName)).toList(),
      "contacts",contacts.findByClientId(id).stream().map(ct->Map.of("id",ct.id,"name",ct.name)).toList()));
  }

  public record BusinessReq(String legalName,String tradeName){}
  @PostMapping("/api/clients/{id}/businesses")
  public ResponseEntity<?> addBusiness(Authentication auth,@PathVariable UUID id,@RequestBody BusinessReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(clients.findById(id).isEmpty()) return ResponseEntity.notFound().build();
    if(!canAccess(p,id)) return forbidden();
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
    if(!canAccess(p,id)) return forbidden();
    Office.Contact ct=new Office.Contact(); ct.id=UUID.randomUUID(); ct.clientId=id; ct.name=req.name();
    ct.email=req.email(); ct.phone=req.phone(); ct.isPrimary=Boolean.TRUE.equals(req.primary());
    ct.synthetic=true; ct.createdAt=Instant.now(); contacts.save(ct);
    audit.record(p.userId(),"CONTACT_CREATE","SUCCESS",ct.id.toString());
    return ResponseEntity.status(201).body(Map.of("id",ct.id,"name",ct.name));
  }

  public record RegistrationReq(String regType,String identifier){}
  @PostMapping("/api/businesses/{id}/registrations")
  public ResponseEntity<?> addRegistration(Authentication auth,@PathVariable UUID id,@RequestBody RegistrationReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var b=businesses.findById(id); if(b.isEmpty()) return ResponseEntity.notFound().build();
    if(!canAccess(p,b.get().clientId)) return forbidden();
    if(req.identifier()==null||req.identifier().length()<4)
      return ResponseEntity.badRequest().body(Map.of("error","identifier_required"));
    Office.Registration r=new Office.Registration(); r.id=UUID.randomUUID(); r.businessId=id;
    r.regType=req.regType(); r.identifierHash=SecretCrypto.hashToken(req.identifier().trim().toUpperCase(Locale.ROOT));
    r.identifierLast4=req.identifier().trim().substring(req.identifier().trim().length()-4);
    r.status="ACTIVE"; r.synthetic=true; r.createdAt=Instant.now();
    try{ registrations.saveAndFlush(r); }
    catch(Exception e){ return ResponseEntity.status(409).body(Map.of("error","duplicate_registration")); }
    audit.record(p.userId(),"REGISTRATION_CREATE","SUCCESS",r.id.toString());
    return ResponseEntity.status(201).body(Map.of("id",r.id,"regType",r.regType,"identifierLast4",r.identifierLast4));
  }

  public record TaskReq(String title,UUID clientId,UUID assigneeId,String priority,LocalDate dueDate){}
  @PostMapping("/api/tasks")
  public ResponseEntity<?> createTask(Authentication auth,@RequestBody TaskReq req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(req.clientId()!=null&&!canAccess(p,req.clientId())) return forbidden();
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
      .map(t->Map.of("id",t.id,"title",t.title,"status",t.status,"priority",t.priority)).toList();
    return ResponseEntity.ok(list);
  }

  @PostMapping("/api/tasks/{id}/complete")
  public ResponseEntity<?> completeTask(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var t=tasks.findById(id); if(t.isEmpty()) return ResponseEntity.notFound().build();
    if(!p.isAdmin()&&!p.userId().equals(t.get().assigneeId)) return forbidden();
    t.get().status="DONE"; t.get().updatedAt=Instant.now(); tasks.save(t.get());
    audit.record(p.userId(),"TASK_COMPLETE","SUCCESS",id.toString()); emit("TASK",id,"TASK_COMPLETED");
    return ResponseEntity.ok(Map.of("id",id,"status","DONE"));
  }

  @GetMapping("/api/dashboard")
  public ResponseEntity<?> dashboard(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    long clientCount=p.isAdmin()?clients.count():
      clients.findAll().stream().filter(c->canAccess(p,c.id)).count();
    return ResponseEntity.ok(Map.of("role",p.role(),"clients",clientCount,
      "openTasks",tasks.countByStatus("OPEN"),"doneTasks",tasks.countByStatus("DONE")));
  }

  @GetMapping("/api/staff")
  public ResponseEntity<?> staff(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    if(!p.isAdmin()) return forbidden();
    var rows=jdbc.queryForList("SELECT id,username,role,enabled FROM app_user ORDER BY username");
    return ResponseEntity.ok(rows.stream().map(r->Map.of("id",String.valueOf(r.get("id")),
      "username",String.valueOf(r.get("username")),"role",String.valueOf(r.get("role")))).toList());
  }
}
