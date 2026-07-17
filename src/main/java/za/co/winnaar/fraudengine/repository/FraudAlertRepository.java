package za.co.winnaar.fraudengine.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import za.co.winnaar.fraudengine.model.FraudAlert;

import java.util.Optional;
import java.util.UUID;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, UUID> {

    Optional<FraudAlert> findByEventId(UUID eventId);

    Page<FraudAlert> findByCustomerId(UUID customerId, Pageable pageable);
}