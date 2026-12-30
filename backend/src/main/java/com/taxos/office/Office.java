package com.taxos.office;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public final class Office {
  private Office() {}

  @Entity(name="Client") @Table(name="client")
  public static class Client {
    @Id public UUID id; public String displayName; public String normalizedName;
    public String clientType; public String status; public boolean synthetic;
    @Version public long version; public Instant createdAt; public Instant updatedAt;
  }
  @Entity(name="Business") @Table(name="business")
  public static class Business {
    @Id public UUID id; public UUID clientId; public String legalName; public String tradeName;
    public String status; public boolean synthetic; @Version public long version; public Instant createdAt;
  }
  @Entity(name="Contact") @Table(name="contact")
  public static class Contact {
    @Id public UUID id; public UUID clientId; public String name; public String email;
    public String phone; @Column(name="is_primary") public boolean isPrimary;
    public boolean synthetic; public Instant createdAt; public String status;
  }
  @Entity(name="Registration") @Table(name="registration")
  public static class Registration {
    @Id public UUID id; public UUID businessId; public String regType;
    public String identifierLookup; public String identifierCiphertext; public short keyVersion;
    public String identifierLast4; public String status;
    public boolean synthetic; public Instant createdAt;
  }
  @Entity(name="OfficeTask") @Table(name="office_task")
  public static class OfficeTask {
    @Id public UUID id; public UUID clientId; public String title; public UUID assigneeId;
    public String status; public String priority; public LocalDate dueDate;
    @Version public long version; public Instant createdAt; public Instant updatedAt;
  }
  @Entity(name="OutboxEvent") @Table(name="outbox_event")
  public static class OutboxEvent {
    @Id public UUID id; public String aggregateType; public UUID aggregateId;
    public String eventType; public String payload; public String status;
    public int attempts; public Instant createdAt; public Instant publishedAt;
  }
  @Entity(name="IdempotencyKey") @Table(name="idempotency_key")
  @IdClass(IdempotencyKey.Key.class)
  public static class IdempotencyKey {
    public static class Key implements java.io.Serializable {
      public UUID actorId; public String idemKey;
      public boolean equals(Object o){return o instanceof Key k&&Objects.equals(actorId,k.actorId)&&Objects.equals(idemKey,k.idemKey);}
      public int hashCode(){return Objects.hash(actorId,idemKey);}
    }
    @Id public UUID actorId; @Id public String idemKey;
    public String requestHash; public UUID responseRef; public Instant createdAt;
  }

  public interface ClientRepository extends JpaRepository<Client,UUID> {
    List<Client> findByNormalizedNameContaining(String q);
    List<Client> findByNormalizedName(String n);
  }
  public interface BusinessRepository extends JpaRepository<Business,UUID> { List<Business> findByClientId(UUID c); }
  public interface ContactRepository extends JpaRepository<Contact,UUID> { List<Contact> findByClientId(UUID c); }
  public interface RegistrationRepository extends JpaRepository<Registration,UUID> { List<Registration> findByBusinessId(UUID b); }
  public interface TaskRepository extends JpaRepository<OfficeTask,UUID> {
    List<OfficeTask> findByAssigneeId(UUID a); long countByStatus(String s);
  }
  public interface OutboxRepository extends JpaRepository<OutboxEvent,UUID> {}
  public interface IdempotencyRepository extends JpaRepository<IdempotencyKey,IdempotencyKey.Key> {}
}
