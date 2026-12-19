package com.taxos.sample;
import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant; import java.util.*;
@Entity @Table(name="sample_resource")
class SampleResource {
  @Id UUID id; @Column(nullable=false) String name; @Column(nullable=false) String state="DRAFT";
  boolean synthetic=true; @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  protected SampleResource(){}
  SampleResource(String n){id=UUID.randomUUID();name=n;}
}
interface SampleResourceRepository extends JpaRepository<SampleResource,UUID>{}
@Entity @Table(name="resource_grant")
class ResourceGrant {
  @Id UUID id; @Column(name="user_id",nullable=false) UUID userId;
  @Column(name="resource_type",nullable=false) String resourceType;
  @Column(name="resource_id",nullable=false) UUID resourceId;
  @Column(nullable=false) String permission;
  protected ResourceGrant(){}
  ResourceGrant(UUID u,String t,UUID r,String p){id=UUID.randomUUID();userId=u;resourceType=t;resourceId=r;permission=p;}
}
interface ResourceGrantRepository extends JpaRepository<ResourceGrant,UUID>{
  boolean existsByUserIdAndResourceTypeAndResourceIdAndPermission(UUID u,String t,UUID r,String p);
}
