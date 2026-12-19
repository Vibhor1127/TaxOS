package com.taxos.guardian;
import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.slf4j.MDC;
import java.time.Instant; import java.util.*;
@Entity @Table(name="guardian_setting")
class GuardianSetting { @Id int id; @Column(name="emergency_paused") boolean emergencyPaused;
  @Column(name="updated_at") Instant updatedAt; }
interface GuardianSettingRepository extends JpaRepository<GuardianSetting,Integer>{}
@Entity @Table(name="guardian_decision")
class GuardianDecision {
  @Id UUID id; @Column(name="correlation_id",nullable=false) String correlationId;
  @Column(name="action_type",nullable=false) String actionType;
  @Column(nullable=false) String decision; @Column(nullable=false) String reason;
  @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  @Column(name="actor_id") UUID actorId;
  @Column(name="resource_ref") String resourceRef;
  @Column(name="policy_version") String policyVersion="guardian-policy-v1";
  boolean simulation=true;
  protected GuardianDecision(){}
  GuardianDecision(String c,String a,String d,String r,UUID actor,String resource){
    id=UUID.randomUUID();correlationId=c;actionType=a;decision=d;reason=r;actorId=actor;resourceRef=resource;}
}
interface GuardianDecisionRepository extends JpaRepository<GuardianDecision,UUID>{}

/** SIMULATION ONLY in M1. Client-supplied flags are never authorization evidence.
 *  Unknown actions deny by default; known external actions deny (no provider wired);
 *  only registered internal simulation actions may ALLOW. Real decisions must derive
 *  authority from trusted server-side records (future milestones). */
@Service
public class GuardianService {
  private final GuardianSettingRepository settings; private final GuardianDecisionRepository decisions;
  GuardianService(GuardianSettingRepository s,GuardianDecisionRepository d){settings=s;decisions=d;}
  public record Evaluation(String actionType, String resourceRef, UUID actorId) {}
  public record Result(String decision, String reason, boolean simulation, String policyVersion) {}
  static final java.util.Set<String> KNOWN_INTERNAL=java.util.Set.of("INTERNAL_NOOP");
  static final java.util.Set<String> KNOWN_EXTERNAL=java.util.Set.of(
    "EMAIL_SEND","WHATSAPP_SEND","VOICE_CALL","PORTAL_SUBMIT");
  public Result evaluate(Evaluation e){
    boolean paused=settings.findById(1).map(s->s.emergencyPaused).orElse(true);
    Result r;
    if(paused) r=new Result("DENY","Emergency pause is active",true,"guardian-policy-v1");
    else if(KNOWN_EXTERNAL.contains(e.actionType()))
      r=new Result("DENY","External actions are not authorized in Milestone 1 (simulation)",true,"guardian-policy-v1");
    else if(!KNOWN_INTERNAL.contains(e.actionType()))
      r=new Result("DENY","Unknown action denied by default (simulation)",true,"guardian-policy-v1");
    else r=new Result("ALLOW","Registered internal simulation action",true,"guardian-policy-v1");
    String cid=MDC.get("correlationId"); if(cid==null) cid=UUID.randomUUID().toString();
    decisions.save(new GuardianDecision(cid,e.actionType(),r.decision(),r.reason(),e.actorId(),e.resourceRef()));
    return r;
  }
  public void setPaused(boolean paused){
    GuardianSetting s=settings.findById(1).orElseThrow(); s.emergencyPaused=paused; s.updatedAt=Instant.now(); settings.save(s);
  }
  public boolean isPaused(){ return settings.findById(1).map(s->s.emergencyPaused).orElse(true); }
}
