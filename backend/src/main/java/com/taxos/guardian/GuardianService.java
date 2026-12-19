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
  protected GuardianDecision(){}
  GuardianDecision(String c,String a,String d,String r){id=UUID.randomUUID();correlationId=c;actionType=a;decision=d;reason=r;}
}
interface GuardianDecisionRepository extends JpaRepository<GuardianDecision,UUID>{}

/** Deterministic deny-by-default policy. No external provider is wired in M1,
 *  so every external action is denied; only internal no-op evaluation is allowed
 *  when not paused and explicitly authorized in the request context. */
@Service
public class GuardianService {
  private final GuardianSettingRepository settings; private final GuardianDecisionRepository decisions;
  GuardianService(GuardianSettingRepository s,GuardianDecisionRepository d){settings=s;decisions=d;}
  public record Evaluation(String actionType, boolean authorized, boolean external) {}
  public record Result(String decision, String reason) {}
  public Result evaluate(Evaluation e){
    boolean paused=settings.findById(1).map(s->s.emergencyPaused).orElse(true);
    Result r;
    if(paused) r=new Result("DENY","Emergency pause is active");
    else if(e.external()) r=new Result("DENY","No external provider is authorized in Milestone 1");
    else if(!e.authorized()) r=new Result("DENY","No valid authorization (deny by default)");
    else r=new Result("ALLOW","Internal action with valid authorization");
    String cid=MDC.get("correlationId"); if(cid==null) cid=UUID.randomUUID().toString();
    decisions.save(new GuardianDecision(cid,e.actionType(),r.decision(),r.reason()));
    return r;
  }
  public void setPaused(boolean paused){
    GuardianSetting s=settings.findById(1).orElseThrow(); s.emergencyPaused=paused; s.updatedAt=Instant.now(); settings.save(s);
  }
  public boolean isPaused(){ return settings.findById(1).map(s->s.emergencyPaused).orElse(true); }
}
