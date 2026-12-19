package com.taxos.guardian;
import com.taxos.audit.AuditService;
import com.taxos.identity.AuthPrincipal;
import jakarta.validation.Valid; import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/api/guardian")
public class GuardianController {
  private final GuardianService guardian; private final AuditService audit;
  GuardianController(GuardianService g,AuditService a){guardian=g;audit=a;}
  /** Simulation request: no client-supplied authorization flags are accepted as evidence. */
  public record EvaluateRequest(@NotBlank String actionType,String resourceRef) {}
  public record PauseRequest(boolean paused) {}
  @PostMapping("/evaluate") @Transactional
  public Map<String,Object> evaluate(Authentication auth,@Valid @RequestBody EvaluateRequest req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    var r=guardian.evaluate(new GuardianService.Evaluation(req.actionType(),req.resourceRef(),p.userId()));
    return Map.of("decision",r.decision(),"reason",r.reason(),
      "simulation",r.simulation(),"policyVersion",r.policyVersion());
  }
  @PostMapping("/emergency-pause") @Transactional
  public Map<String,Object> pause(Authentication auth,@RequestBody PauseRequest req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    guardian.setPaused(req.paused());
    audit.record(p.userId(),"GUARDIAN_EMERGENCY_PAUSE","SUCCESS","paused="+req.paused());
    return Map.of("emergencyPaused",guardian.isPaused());
  }
  @GetMapping("/status")
  public Map<String,Object> status(){ return Map.of("emergencyPaused",guardian.isPaused()); }
}
