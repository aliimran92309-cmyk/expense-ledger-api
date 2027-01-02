# Expense Ledger · Spending analytics

A Codex-assisted learning project prepared for Ali Imran. Codex generated this implementation and the tests. Local, single-user demo with synthetic expenses in one currency. No authentication, real financial records, account connections or production deployment.

## Run the dashboard

Use JDK 21, Maven 3.9.x, Node 24 and npm. The first build downloads dependencies. In the extracted project root run

```sh
npm ci
npm run build
mvn package
java -jar target/expense-ledger-api-1.0.0.jar
```

Open http://127.0.0.1:8080/ and stop with Ctrl+C. H2 keeps the local ledger under ./data between launches. Rebuild the UI before packaging after React changes. The source archive excludes generated assets, installed packages and database files.

## Walkthrough

On a fresh ledger, use **New expense** four times. Enter Food 10.10, Food 0.20 and Transit 2.00 on 2026-01-02. Add Food 50.00 on 2026-01-01.

1. Check the overall total of 62.30. The bars show how spending splits between categories.
2. Set both dates to 2026-01-02, type food in Filter category and choose one row. The total stays 10.30 when moving from the 0.20 row to the 10.10 row. Both rows count.
3. Switch to transit. Expect 2.00 and one expense. Clear filters to see all four. Saving keeps the filters and returns to page one.

## How it works

Vite builds the React UI into Spring Boot's static resources. The browser calls the same origin. React cancels superseded reads and renders results only for the active query. Dates remain ISO calendar strings from the form through Java LocalDate and H2 DATE. Money enters the UI as text, travels to BigDecimal and DECIMAL(12,2), and returns from the dashboard as fixed-scale strings. Integer cents determine bar proportions.

LedgerController uses one parameterized SQL predicate for rows, count and grouped sums. Dashboard reads share a serializable transaction. Only rows get a limit and offset. Order is newest date first, then highest ID. There are no edit or delete operations.

```sh
curl -i http://127.0.0.1:8080/expenses -H 'Content-Type: application/json' \
  -d '{"category":"Food","amount":10.10,"spentOn":"2026-01-02"}'
curl 'http://127.0.0.1:8080/expenses/dashboard?category=food&from=2026-01-02&to=2026-01-02&page=0&size=1'
```

POST /expenses returns 201. Categories permit 1–40 ASCII letters and spaces, require a letter and normalize case and spacing. Amounts must be positive with at most ten integer digits and two decimal places. Invalid inputs return 400.

GET /expenses and GET /expenses/summary retain the original arrays and numeric amounts. All reads support category (exact after normalization), from and to (inclusive). The list stays unpaged unless page or size is provided. Page starts at zero, size ranges from 1 to 100 and defaults to 10. Summary ignores pagination after validation. GET /expenses/dashboard always pages rows and returns rows, count, total and groups.

## Verification

```sh
mvn test
npx playwright install chromium
npm test
```

Run the browser test after packaging. It starts the JAR on a temporary port with in-memory H2 and shuts it down afterward. Set CHROMIUM to an existing executable to skip the browser download. Set SCREENSHOT to an output PNG path to capture the four-row view.

16 MockMvc cases cover the original API, validation, inclusive dates, filtered totals and page boundaries. Playwright exercises the form, empty state, dates in Los Angeles time, paging, a delayed food response after transit, invalid filters, a simulated 503 and retry, and horizontal overflow at 375px in Chromium. Other browser engines and screen readers have not been tested.

## Independent challenge for Ali

Add an optional minimum amount to the UI and shared SQL filter. With a 10.10 threshold, test that 10.09 is excluded and 10.10 is included in the list, count, total and category bars. Reject negative thresholds and more than two decimal places.
