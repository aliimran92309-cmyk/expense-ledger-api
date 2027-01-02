package demo.ledger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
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
        String category = normalize(input.category());
        return db.sql("""
                SELECT id, category, amount, spent_on FROM FINAL TABLE (
                    INSERT INTO expense(category, amount, spent_on) VALUES (?, ?, ?)
                )
                """)
            .params(category, input.amount(), input.spentOn())
            .query(Expense.class).single();
    }

    private static String normalize(String value) {
        return value.trim().replaceAll(" +", " ").toLowerCase(Locale.ROOT);
    }

    record Filter(String category, LocalDate from, LocalDate to, Integer page, Integer size) {
        Filter {
            if (category != null) {
                if (category.isBlank() || !category.matches("[a-zA-Z ]{1,40}")) throw new BadFilter();
                category = normalize(category);
            }
            if (from != null && to != null && from.isAfter(to)) throw new BadFilter();
            if (page != null && page < 0 || size != null && (size < 1 || size > 100)) throw new BadFilter();
        }

        int limit() { return size == null ? 10 : size; }
        long offset() { return page == null ? 0 : (long) page * limit(); }
    }

    static class BadFilter extends RuntimeException {}

    private JdbcClient.StatementSpec filtered(String columns, Filter filter, String suffix) {
        return db.sql("SELECT " + columns + " " + """
                 FROM expense
                 WHERE (:category IS NULL OR category = :category)
                   AND (:start IS NULL OR spent_on >= :start)
                   AND (:endDate IS NULL OR spent_on <= :endDate)
                """ + suffix)
            .param("category", filter.category())
            .param("start", filter.from())
            .param("endDate", filter.to());
    }

    @GetMapping
    List<Expense> list(@ModelAttribute Filter filter) {
        return rows(filter, filter.page() != null || filter.size() != null);
    }

    private List<Expense> rows(Filter filter, boolean paged) {
        String order = " ORDER BY spent_on DESC, id DESC";
        if (paged) order += " LIMIT :size OFFSET :offset";
        var query = filtered("id, category, amount, spent_on", filter, order);
        if (paged) query = query.param("size", filter.limit()).param("offset", filter.offset());
        return query.query(Expense.class).list();
    }

    @GetMapping("/summary")
    List<Total> summary(@ModelAttribute Filter filter) {
        return filtered("category, SUM(amount) AS total", filter, " GROUP BY category ORDER BY category")
            .query(Total.class).list();
    }

    record Row(long id, String category, String amount, LocalDate spentOn) {}
    record Group(String category, String total) {}
    record Dashboard(List<Row> rows, long count, String total, List<Group> groups) {}

    @GetMapping("/dashboard")
    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    public Dashboard dashboard(@ModelAttribute Filter filter) {
        var groups = summary(filter);
        var total = groups.stream().map(Total::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        long count = filtered("COUNT(*)", filter, "").query(Long.class).single();
        return new Dashboard(rows(filter, true).stream()
            .map(e -> new Row(e.id(), e.category(), e.amount().toPlainString(), e.spentOn())).toList(),
            count, total.setScale(2).toPlainString(),
            groups.stream().map(g -> new Group(g.category(), g.total().toPlainString())).toList());
    }
}
