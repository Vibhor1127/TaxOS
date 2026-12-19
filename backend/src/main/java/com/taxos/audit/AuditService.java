package com.taxos.audit;
import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.slf4j.MDC;
import java.time.Instant; import java.util.UUID;
@Entity @Table(name="audit_event")
class AuditEvent {
  @Id UUID id; @Column(name="correlation_id",nullable=false) String correlationId;
  @Column(name="actor_id") UUID actorId;
  @Column(name="event_type",nullable=false) String eventType;
  @Column(nullable=false) String outcome; @Column(nullable=false) String detail;
  @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  protected AuditEvent(){}
  AuditEvent(String c,UUID a,String t,String o,String d){id=UUID.randomUUID();correlationId=c;actorId=a;eventType=t;outcome=o;detail=d;}
}
interface AuditEventRepository extends JpaRepository<AuditEvent,UUID>{}
@Service
public class AuditService {
  private final AuditEventRepository repo;
  AuditService(AuditEventRepository r){repo=r;}
  public void record(UUID actor,String type,String outcome,String detail){
    String cid=MDC.get("correlationId"); if(cid==null) cid=UUID.randomUUID().toString();
    repo.save(new AuditEvent(cid,actor,type,outcome,detail));
  }
}
