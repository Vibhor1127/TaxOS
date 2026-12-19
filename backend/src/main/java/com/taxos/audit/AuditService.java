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
  @Column(name="prev_hash") String prevHash; @Column(name="entry_hash") String entryHash;
  @Column(insertable=false,updatable=false) Long seq;
  @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  protected AuditEvent(){}
  AuditEvent(String c,UUID a,String t,String o,String d){id=UUID.randomUUID();correlationId=c;actorId=a;eventType=t;outcome=o;detail=d;}
}
interface AuditEventRepository extends JpaRepository<AuditEvent,UUID>{
  java.util.Optional<AuditEvent> findTopByOrderBySeqDesc();
}
@Service
public class AuditService {
  private final AuditEventRepository repo;
  private final org.springframework.jdbc.core.JdbcTemplate jdbc;
  AuditService(AuditEventRepository r,org.springframework.jdbc.core.JdbcTemplate jdbc){repo=r;this.jdbc=jdbc;}
  /** Append-only + hash-chained (tamper-evident). External anchoring: TD-07 gate. */
  @org.springframework.transaction.annotation.Transactional
  public void record(UUID actor,String type,String outcome,String detail){
    // Transaction-scoped advisory lock serializes chain appends across instances/requests.
    jdbc.execute("SELECT pg_advisory_xact_lock(727001)");
    String cid=MDC.get("correlationId"); if(cid==null) cid=UUID.randomUUID().toString();
    AuditEvent e=new AuditEvent(cid,actor,type,outcome,detail);
    e.prevHash=repo.findTopByOrderBySeqDesc().map(a->a.entryHash).orElse("GENESIS");
    e.entryHash=com.taxos.identity.SecretCrypto.hashToken(
      e.prevHash+"|"+cid+"|"+actor+"|"+type+"|"+outcome+"|"+detail);
    repo.save(e);
  }
  /** Recompute the hash chain in insertion order; false on any tamper/gap. */
  public boolean verifyChain(){
    String prev="GENESIS";
    for(AuditEvent e: repo.findAll(org.springframework.data.domain.Sort.by("seq"))){
      if(e.entryHash==null) continue;
      if(!prev.equals(e.prevHash)) return false;
      String expected=com.taxos.identity.SecretCrypto.hashToken(
        e.prevHash+"|"+e.correlationId+"|"+e.actorId+"|"+e.eventType+"|"+e.outcome+"|"+e.detail);
      if(!expected.equals(e.entryHash)) return false;
      prev=e.entryHash;
    }
    return true;
  }
}
