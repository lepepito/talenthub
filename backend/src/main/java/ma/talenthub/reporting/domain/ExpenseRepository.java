package ma.talenthub.reporting.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    List<Expense> findBySpentOnBetweenOrderBySpentOnDescCreatedAtDesc(LocalDate from, LocalDate to);
}
