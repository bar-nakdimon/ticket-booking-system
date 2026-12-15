# Locking approaches compared

Question: when many users try to hold the same ticket, how do we make sure that only one gets it?

## The four approaches

| Approach | How it works | Safe? |
|---|---|---|
| Naive | Read the status, check it in Java, then write | **No** |
| Pessimistic | `SELECT ... FOR UPDATE` locks the row, then check and write | Yes |
| Optimistic | Read a `version`, then write only if the version is unchanged | Yes |
| Conditional UPDATE (used here) | `UPDATE ... WHERE id = ? AND status = 'AVAILABLE'` | Yes |

The naive approach fails because two users can both read `AVAILABLE` before either of them writes. Both then believe
that they got the ticket. `HoldStrategyTests` forces exactly this order and gets two winners.

In the conditional UPDATE, PostgreSQL locks the row while changing it. A second user waits, and PostgreSQL then checks
the `WHERE` condition again against the new status. It no longer matches, so 0 rows are updated.

## Measurements

Median time for 5,000 hold attempts by 10 threads. Lower is better. The benchmark was run twice.

| Approach | Different tickets, run 1 / run 2 | Same ticket, run 1 / run 2 | Most tickets "sold" out of 500 |
|---|---|---|---|
| Naive | 3323 / 2570 ms | 6959 / 7037 ms | **5000** |
| Pessimistic | 3282 / 2647 ms | 6951 / 5902 ms | 500 |
| Optimistic | 3313 / 2583 ms | 7024 / 5962 ms | 500 |
| Conditional UPDATE | **2347 / 1790 ms** | **6011 / 5399 ms** | 500 |

- **Different tickets:** the conditional UPDATE took about 30% less time than the other safe approaches in both runs.
  It sends one statement, and the others send two.
- **Same ticket:** its median was also the lowest, by about 9% to 14%, but the ranges of the rounds overlap. Treat this
  as a small difference, not a clear result.
- Pessimistic and optimistic locking were about equal here.
- **Naive:** at worst, all 10 users "got" every ticket.

### Conditions and limits

- Windows 11 laptop, 12 logical CPUs, PostgreSQL 17 in Docker Desktop, 10 database connections.
- Each run has one warm-up round and 7 measured rounds per approach. The order of the approaches rotates.
- "Same ticket" means 10 users competing for each of 500 tickets. "Different tickets" means 5,000 tickets, one user each.
- All threads wait for each other before every attempt, which adds the same kind of overhead to every approach.
- Everything ran on one machine, so use the numbers to compare approaches, not to predict production speed.

Run it again with `./mvnw test -Dtest=LockingBenchmark`. It is not part of the normal build.

## When the others are a better choice

- **Pessimistic:** when the decision needs several steps or reads after locking. Cost: others wait for the whole
  transaction. In JPA: `@Lock(LockModeType.PESSIMISTIC_WRITE)` on a repository method.
- **Optimistic:** when conflicts are rare and there is time between reading and saving, such as a user editing a form.
  Cost: the loser must handle an error or retry. In JPA: a `@Version` field, which fails with an optimistic locking
  exception.
- **Conditional UPDATE:** when the rule fits in one `WHERE` condition, as it does here. Cost: the rule lives in a query,
  and Hibernate does not refresh entities that are already loaded.
