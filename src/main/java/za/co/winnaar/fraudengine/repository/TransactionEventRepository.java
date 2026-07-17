package za.co.winnaar.fraudengine.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import za.co.winnaar.fraudengine.model.TransactionEventRecord;

import java.time.Instant;
import java.util.UUID;

public interface TransactionEventRepository extends JpaRepository<TransactionEventRecord, UUID> {

    long countByCustomerIdAndOccurredAtGreaterThanEqual(UUID customerId, Instant windowStart);
}