# Expense Ledger API

A Codex-assisted learning project prepared for Ali Imran. Codex generated the starter implementation and tests for independent practice with synthetic data. This is a local, single-user demo with no authentication. Use invented expenses in one currency.

## Run

Install JDK 21 and Maven 3.9.x. The first build needs access to Maven Central. From the extracted project directory run

```sh
mvn package
java -jar target/expense-ledger-api-1.0.0.jar
```

The build runs the tests. Use `mvn test` to run them separately against an isolated in-memory database. Stop the server with Ctrl+C.

## Walkthrough for Ali

In a second terminal, create a synthetic expense and inspect both views.

```sh
url=http://127.0.0.1:8080/expenses
curl -i "$url" -H 'Content-Type: application/json' \
  -d '{"category":" Food ","amount":4.25,"spentOn":"2025-03-01"}'
curl "$url"
curl "$url/summary"
```

On a fresh database the POST returns 201 and a generated ID. Repeat with category `food` and amount 0.75. The list shows two rows, newest date first, with higher IDs first on ties. The summary shows one food total of 5.00. Restart from the same directory to see both entries again.

Try a zero amount. Expect HTTP 400 and `{"code":"INVALID_FIELDS","fields":["amount"]}`. An unreadable JSON body returns 400 with code `INVALID_BODY` and an empty fields array.

## Follow a request

1. Spring MVC binds JSON to LedgerController.Input. Bean Validation checks the date, category (1–40 ASCII letters and spaces, no blank names) and positive amount (up to ten integer and two fractional digits). InputErrors formats failures.
2. LedgerController normalizes case and spacing. Spring JDBC binds parameters and H2's FINAL TABLE returns the inserted row in one statement.
3. schema.sql creates the table on startup if absent. H2 stores data under ./data. BigDecimal and SQL DECIMAL preserve cents. SQL groups totals by category in alphabetical order.

## Exercise

Add an optional `?category=food` filter to GET /expenses. Reuse the normalization logic and bind the filter as a SQL parameter. Write a test with food and bus entries proving the filter returns only food and the unfiltered list still returns both.
