package com.airexon.trainertrack.audit;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;

/** Deliberately not a CrudRepository: there is no update or delete. */
public interface AdminAuditRepository extends Repository<AdminAudit, Long>, JpaSpecificationExecutor<AdminAudit> {

    AdminAudit save(AdminAudit entry);

    long count();
}
