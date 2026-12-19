package com.taxos.sample;
import com.taxos.audit.AuditService;
import com.taxos.identity.AuthPrincipal;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
/** Synthetic protected resource demonstrating role + resource-grant authorization (M1). */
@RestController
public class SampleController {
  private final SampleResourceRepository resources; private final ResourceGrantRepository grants;
  private final AuditService audit;
  SampleController(SampleResourceRepository r,ResourceGrantRepository g,AuditService a){resources=r;grants=g;audit=a;}

  @GetMapping("/api/sample-resources/{id}")
  public ResponseEntity<?> get(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    Optional<SampleResource> found=resources.findById(id);
    if(found.isEmpty()) return ResponseEntity.notFound().build();
    boolean allowed=p.isAdmin()||grants.existsByUserIdAndResourceTypeAndResourceIdAndPermission(p.userId(),"SAMPLE",id,"READ");
    if(!allowed){ audit.record(p.userId(),"RESOURCE_ACCESS","DENIED","No grant for sample resource");
      return ResponseEntity.status(403).body(Map.of("error","forbidden")); }
    SampleResource r=found.get();
    return ResponseEntity.ok(Map.of("id",r.id,"name",r.name,"state",r.state,"synthetic",r.synthetic));
  }

  @PostMapping("/api/admin/sample-resources/{id}/advance") @Transactional
  public ResponseEntity<?> advance(Authentication auth,@PathVariable UUID id){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    Optional<SampleResource> found=resources.findById(id);
    if(found.isEmpty()) return ResponseEntity.notFound().build();
    SampleResource r=found.get(); String from=r.state; r.state="REVIEWED"; resources.save(r);
    audit.record(p.userId(),"SAMPLE_STATE_CHANGE","SUCCESS",from+" -> REVIEWED");
    return ResponseEntity.ok(Map.of("id",r.id,"state",r.state));
  }
}
