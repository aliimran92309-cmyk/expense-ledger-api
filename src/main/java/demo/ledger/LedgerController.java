package demo.ledger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/expenses")
class LedgerController {
    record Input(
        @NotBlank @Size(max = 40) @Pattern(regexp = "[a-zA-Z ]+") String category,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal amount,
        @NotNull LocalDate spentOn
    ) {}
    record Expense(long id, String category, BigDecimal amount, LocalDate spentOn) {}
    record Total(String category, BigDecimal total) {}

    private final JdbcClient db;

    LedgerController(JdbcClient db) {
        this.db = db;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Expense create(@Valid @RequestBody Input input) {
        String category = input.category().trim().replaceAll(" +", " ").toLowerCase(Locale.ROOT);
        return db.sql("""
                SELECT id, category, amount, spent_on FROM FINAL TABLE (
                    INSERT INTO expense(category, amount, spent_on) VALUES (?, ?, ?)
                )
                """)
            .params(category, input.amount(), input.spentOn())
            .query(Expense.class).single();
    }

    @GetMapping
    List<Expense> list() {
        return db.sql("""
                SELECT id, category, amount, spent_on FROM expense
                ORDER BY spent_on DESC, id DESC
                """).query(Expense.class).list();
    }

    @GetMapping("/summary")
    List<Total> summary() {
        return db.sql("""
                SELECT category, SUM(amount) AS total FROM expense
                GROUP BY category ORDER BY category
                """).query(Total.class).list();
    }
}
