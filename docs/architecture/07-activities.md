# 7. Activity diagrams — the tricky decisions

An **activity diagram** is a flowchart for one piece of logic: decisions (diamonds) and steps.
Draw one whenever a rule has more than two branches — then each branch becomes a test.

## 7.1 "Is Dr. X working at this time?" (proposed, spec §3.1)

```mermaid
flowchart TD
    start([date + time + dentist]) --> ex{One-day exception<br/>for that date?}
    ex -- "yes, day off" --> no([Not available])
    ex -- "yes, custom hours" --> inEx{Time inside<br/>those hours?}
    ex -- no --> wp[Find the weekly pattern whose<br/>effectiveFrom is the latest ≤ date]
    wp --> inWp{Time inside that<br/>weekday's hours?}
    inEx -- no --> no
    inWp -- no --> no
    inEx -- yes --> ov{Overlaps another booking<br/>that holds time?}
    inWp -- yes --> ov
    ov -- yes --> no
    ov -- no --> yes([Available])
```

Tests that fall straight out of it: day off; custom hours inside/outside; permanent change before
vs. after its effective date; overlap with PENDING (held) vs. CANCELLED (free) vs. COMPLETED early.

## 7.2 Receipt total (proposed, spec §3.4)

```mermaid
flowchart TD
    a[subtotal = sum of line prices] --> d{Discount?}
    d -- percent --> d1[discount = subtotal × p / 100]
    d -- fixed --> d2[discount = min of amount and subtotal]
    d -- none --> d3[discount = 0]
    d1 & d2 & d3 --> b[base = subtotal − discount]
    b --> t{Tax rate typed?}
    t -- yes --> t1[tax = base × rate / 100]
    t -- no --> t2[tax = 0]
    t1 & t2 --> r[total = base + tax<br/>round half-up to 2 decimals]
```
Worked example from the spec: 2,000 − 10% = 1,800; tax 14% = 252; **total 2,052**.

## 7.3 Monthly salary (proposed, spec §3.7)

```mermaid
flowchart TD
    s[monthly salary, days/week, hours/day] --> h[hours per month =<br/>days × hours × 52 / 12]
    h --> p[hour price = salary / hours per month]
    p --> e[extra pay = extra hours × hour price × overtime multiplier]
    p --> m[deduction = missing hours × hour price]
    e & m --> f[final = salary + extra pay − deduction<br/>round half-up to 2 decimals at the end]
```
Example from the spec: 10,000; 4 days × 5 h → 86.67 h → 115.38/h; +6 h −3 h → **10,346.14**.

**Rounding rule:** keep full precision through the calculation, round once at the end. Rounding
the hour price first (115.38) and then multiplying gives slightly different results — decide once,
write a test with the spec's example, and never change it silently.
