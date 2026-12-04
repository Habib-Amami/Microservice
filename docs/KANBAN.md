# Microservices Kanban Board

Board for the delivery of the microservices platform: from the initial bootstrap of the multi-module repository up to the always-on SonarQube and Nexus quality pipeline.

- **Live board:** https://github.com/users/Habib-Amami/projects/3 (GitHub Projects v2, **Kanban** view)
- **Milestone:** v1.0 — Demo Ready
- **Tickets:** 36 issues, all closed as completed
- **Status:** all planned delivery work is **Done**.

## How to read this board

- Columns map to the delivery phases: platform foundation, business services, API/integration, reliability and messaging, observability, developer experience, quality and security, documentation.
- Tickets are named `[MS-XX]` and each one links to the GitHub issue that closed it.
- The board is a **retrospective view**: the ticket statuses were restored from the actual commit history delivered during the sprint-like period of 2026-11-17 through 2026-12-04.

## Board

### ✅ Done
#### Platform foundation

- **MS-01** — Bootstrap the microservices platform and repository — completed 2026-11-17 — [MS-01](https://github.com/Habib-Amami/Microservice/issues/49)
- **MS-02** — Fix Testcontainers on Docker Engine 29 — completed 2026-11-17 — [MS-02](https://github.com/Habib-Amami/Microservice/issues/50)
- **MS-03** — Remove the legacy monolith after migration — completed 2026-11-18 — [MS-03](https://github.com/Habib-Amami/Microservice/issues/51)
- **MS-04** — Group business services under services/ and update paths — completed 2026-11-19 — [MS-04](https://github.com/Habib-Amami/Microservice/issues/52)

#### Business services and correctness

- **MS-05** — Fix invoice logic defects in the monolith and payment service — completed 2026-11-18 — [MS-05](https://github.com/Habib-Amami/Microservice/issues/53)
- **MS-06** — Expose stockId as an inventory-owned read projection — completed 2026-11-18 — [MS-06](https://github.com/Habib-Amami/Microservice/issues/54)
- **MS-07** — Require a stock when creating or editing a product — completed 2026-11-18 — [MS-07](https://github.com/Habib-Amami/Microservice/issues/55)
- **MS-08** — Repair assignment lifecycle, invoice cancellation and gateway routing — completed 2026-11-18 — [MS-08](https://github.com/Habib-Amami/Microservice/issues/56)
- **MS-09** — Add idempotent stock assignment — completed 2026-11-20 — [MS-09](https://github.com/Habib-Amami/Microservice/issues/57)
- **MS-10** — Enforce payment correctness: idempotency, balance cap, reversal and reconciliation — completed 2026-12-01 — [MS-10](https://github.com/Habib-Amami/Microservice/issues/58)
- **MS-11** — Add payment UI status and reconciliation — completed 2026-12-02 — [MS-11](https://github.com/Habib-Amami/Microservice/issues/59)

#### API and integration

- **MS-12** — Add Swagger/OpenAPI to all six services — completed 2026-11-19 — [MS-12](https://github.com/Habib-Amami/Microservice/issues/60)
- **MS-13** — Add a Postman collection for the main flows — completed 2026-11-19 — [MS-13](https://github.com/Habib-Amami/Microservice/issues/61)
- **MS-14** — Add a load-balancing verification script — completed 2026-11-19 — [MS-14](https://github.com/Habib-Amami/Microservice/issues/62)
- **MS-15** — Add consumer and provider contract tests for every Feign client — completed 2026-12-01 — [MS-15](https://github.com/Habib-Amami/Microservice/issues/63)
- **MS-16** — Add an aggregated Swagger UI at the gateway — completed 2026-12-04 — [MS-16](https://github.com/Habib-Amami/Microservice/issues/64)
- **MS-17** — Hide internal endpoints from the aggregated Swagger — completed 2026-12-04 — [MS-17](https://github.com/Habib-Amami/Microservice/issues/65)

#### Reliability and messaging

- **MS-18** — Add Resilience4j circuit breakers and retries — completed 2026-11-19 — [MS-18](https://github.com/Habib-Amami/Microservice/issues/66)
- **MS-19** — Add CQRS with Axon Server and document its operations — completed 2026-11-20 — [MS-19](https://github.com/Habib-Amami/Microservice/issues/67)
- **MS-20** — Add gateway inbound rate limiting — completed 2026-11-20 — [MS-20](https://github.com/Habib-Amami/Microservice/issues/68)
- **MS-21** — Switch distributed tracing to Zipkin — completed 2026-11-19 — [MS-21](https://github.com/Habib-Amami/Microservice/issues/69)

#### Observability and operations

- **MS-22** — Add Prometheus and Grafana metrics — completed 2026-11-18 — [MS-22](https://github.com/Habib-Amami/Microservice/issues/70)
- **MS-23** — Add Loki and Promtail log aggregation — completed 2026-11-18 — [MS-23](https://github.com/Habib-Amami/Microservice/issues/71)
- **MS-24** — Add an artifact cleanup script — completed 2026-11-19 — [MS-24](https://github.com/Habib-Amami/Microservice/issues/72)

#### Developer experience

- **MS-25** — Add a local runbook and one-command stack launcher — completed 2026-11-18 — [MS-25](https://github.com/Habib-Amami/Microservice/issues/73)
- **MS-26** — Add end-to-end demo seeding and move seed data into owning services — completed 2026-11-18 — [MS-26](https://github.com/Habib-Amami/Microservice/issues/74)
- **MS-27** — Add a one-command end-to-end smoke test — completed 2026-12-02 — [MS-27](https://github.com/Habib-Amami/Microservice/issues/75)
- **MS-28** — Add a full Docker Compose stack with multistage images — completed 2026-11-18 — [MS-28](https://github.com/Habib-Amami/Microservice/issues/76)
- **MS-29** — Make the frontend Docker build offline-safe — completed 2026-12-04 — [MS-29](https://github.com/Habib-Amami/Microservice/issues/77)

#### Quality and security

- **MS-30** — Build and test all Maven modules and the frontend in CI — completed 2026-11-18 — [MS-30](https://github.com/Habib-Amami/Microservice/issues/78)
- **MS-31** — Cache the Maven wrapper and retry flaky downloads — completed 2026-11-18 — [MS-31](https://github.com/Habib-Amami/Microservice/issues/79)
- **MS-32** — Add quality gates: JaCoCo, ESLint and Prettier — completed 2026-12-04 — [MS-32](https://github.com/Habib-Amami/Microservice/issues/80)
- **MS-33** — Add CodeQL security scanning — completed 2026-12-04 — [MS-33](https://github.com/Habib-Amami/Microservice/issues/81)
- **MS-34** — Keep Dependabot updates grouped and low-noise — completed 2026-12-04 — [MS-34](https://github.com/Habib-Amami/Microservice/issues/82)
- **MS-35** — Run SonarQube and Nexus with the stack and in CI — completed 2026-12-04 — [MS-35](https://github.com/Habib-Amami/Microservice/issues/83)

#### Documentation

- **MS-36** — Reconcile documentation with the implemented stack — completed 2026-11-19 — [MS-36](https://github.com/Habib-Amami/Microservice/issues/84)

### 🚧 In Progress

_No ticket is in progress. The final ticket of the delivery was completed and closed today._

### 📋 Backlog

Proposed future work (not yet tracked as tickets, so they stay outside the delivered board):

- Gateway-level authentication and authorization (security hardening).
- API versioning beyond the current `/v1`-style paths.
- Deployment automation such as Kubernetes or Helm manifests.

## Ticket register

| Ticket | Title | Epic | Labels | Status | Completed | Issue | Commits |
|---|---|---|---|---|---|---|
| MS-01 | Bootstrap the microservices platform and repository | Platform foundation | area: backend, area: devops | ✅ Done | 2026-11-17 | [MS-01](https://github.com/Habib-Amami/Microservice/issues/49) | `fcb2bd1` |
| MS-02 | Fix Testcontainers on Docker Engine 29 | Platform foundation | area: quality, area: devops | ✅ Done | 2026-11-17 | [MS-02](https://github.com/Habib-Amami/Microservice/issues/50) | `8bdb314` |
| MS-03 | Remove the legacy monolith after migration | Platform foundation | area: backend | ✅ Done | 2026-11-18 | [MS-03](https://github.com/Habib-Amami/Microservice/issues/51) | `d0a6288` |
| MS-04 | Group business services under services/ and update paths | Platform foundation | area: devops | ✅ Done | 2026-11-19 | [MS-04](https://github.com/Habib-Amami/Microservice/issues/52) | `57889a2` |
| MS-05 | Fix invoice logic defects in the monolith and payment service | Business services and correctness | area: backend | ✅ Done | 2026-11-18 | [MS-05](https://github.com/Habib-Amami/Microservice/issues/53) | `4cb4b03` |
| MS-06 | Expose stockId as an inventory-owned read projection | Business services and correctness | area: backend | ✅ Done | 2026-11-18 | [MS-06](https://github.com/Habib-Amami/Microservice/issues/54) | `5d0c05d` |
| MS-07 | Require a stock when creating or editing a product | Business services and correctness | area: backend, area: frontend | ✅ Done | 2026-11-18 | [MS-07](https://github.com/Habib-Amami/Microservice/issues/55) | `b662c0f`, `bb20201` |
| MS-08 | Repair assignment lifecycle, invoice cancellation and gateway routing | Business services and correctness | area: backend | ✅ Done | 2026-11-18 | [MS-08](https://github.com/Habib-Amami/Microservice/issues/56) | `6ce2f10` |
| MS-09 | Add idempotent stock assignment | Business services and correctness | area: backend | ✅ Done | 2026-11-20 | [MS-09](https://github.com/Habib-Amami/Microservice/issues/57) | `88aaea6` |
| MS-10 | Enforce payment correctness: idempotency, balance cap, reversal and reconciliation | Business services and correctness | area: backend | ✅ Done | 2026-12-01 | [MS-10](https://github.com/Habib-Amami/Microservice/issues/58) | `0bf97b9` |
| MS-11 | Add payment UI status and reconciliation | Business services and correctness | area: frontend | ✅ Done | 2026-12-02 | [MS-11](https://github.com/Habib-Amami/Microservice/issues/59) | `284db4a` |
| MS-12 | Add Swagger/OpenAPI to all six services | API and integration | area: backend, area: docs | ✅ Done | 2026-11-19 | [MS-12](https://github.com/Habib-Amami/Microservice/issues/60) | `696c97e` |
| MS-13 | Add a Postman collection for the main flows | API and integration | area: docs | ✅ Done | 2026-11-19 | [MS-13](https://github.com/Habib-Amami/Microservice/issues/61) | `696c97e` |
| MS-14 | Add a load-balancing verification script | API and integration | area: devops | ✅ Done | 2026-11-19 | [MS-14](https://github.com/Habib-Amami/Microservice/issues/62) | `696c97e` |
| MS-15 | Add consumer and provider contract tests for every Feign client | API and integration | area: quality, area: backend | ✅ Done | 2026-12-01 | [MS-15](https://github.com/Habib-Amami/Microservice/issues/63) | `03af5e0` |
| MS-16 | Add an aggregated Swagger UI at the gateway | API and integration | area: backend, area: frontend | ✅ Done | 2026-12-04 | [MS-16](https://github.com/Habib-Amami/Microservice/issues/64) | `ce71e75` |
| MS-17 | Hide internal endpoints from the aggregated Swagger | API and integration | area: backend | ✅ Done | 2026-12-04 | [MS-17](https://github.com/Habib-Amami/Microservice/issues/65) | `27448ae` |
| MS-18 | Add Resilience4j circuit breakers and retries | Reliability and messaging | area: backend | ✅ Done | 2026-11-19 | [MS-18](https://github.com/Habib-Amami/Microservice/issues/66) | `55b09f5` |
| MS-19 | Add CQRS with Axon Server and document its operations | Reliability and messaging | area: backend, area: docs, area: devops | ✅ Done | 2026-11-20 | [MS-19](https://github.com/Habib-Amami/Microservice/issues/67) | `55b09f5`, `d27dca8` |
| MS-20 | Add gateway inbound rate limiting | Reliability and messaging | area: backend, area: devops | ✅ Done | 2026-11-20 | [MS-20](https://github.com/Habib-Amami/Microservice/issues/68) | `88aaea6` |
| MS-21 | Switch distributed tracing to Zipkin | Reliability and messaging | area: devops | ✅ Done | 2026-11-19 | [MS-21](https://github.com/Habib-Amami/Microservice/issues/69) | `55b09f5` |
| MS-22 | Add Prometheus and Grafana metrics | Observability and operations | area: devops | ✅ Done | 2026-11-18 | [MS-22](https://github.com/Habib-Amami/Microservice/issues/70) | `b73dfab` |
| MS-23 | Add Loki and Promtail log aggregation | Observability and operations | area: devops | ✅ Done | 2026-11-18 | [MS-23](https://github.com/Habib-Amami/Microservice/issues/71) | `b73dfab` |
| MS-24 | Add an artifact cleanup script | Observability and operations | area: devops | ✅ Done | 2026-11-19 | [MS-24](https://github.com/Habib-Amami/Microservice/issues/72) | `5becfc8` |
| MS-25 | Add a local runbook and one-command stack launcher | Developer experience | area: docs, area: devops | ✅ Done | 2026-11-18 | [MS-25](https://github.com/Habib-Amami/Microservice/issues/73) | `5139da9` |
| MS-26 | Add end-to-end demo seeding and move seed data into owning services | Developer experience | area: backend | ✅ Done | 2026-11-18 | [MS-26](https://github.com/Habib-Amami/Microservice/issues/74) | `b55328f`, `8389892` |
| MS-27 | Add a one-command end-to-end smoke test | Developer experience | area: quality | ✅ Done | 2026-12-02 | [MS-27](https://github.com/Habib-Amami/Microservice/issues/75) | `284db4a`, `4adc94e` |
| MS-28 | Add a full Docker Compose stack with multistage images | Developer experience | area: devops | ✅ Done | 2026-11-18 | [MS-28](https://github.com/Habib-Amami/Microservice/issues/76) | `b73dfab` |
| MS-29 | Make the frontend Docker build offline-safe | Developer experience | area: devops, area: frontend | ✅ Done | 2026-12-04 | [MS-29](https://github.com/Habib-Amami/Microservice/issues/77) | `19308c3` |
| MS-30 | Build and test all Maven modules and the frontend in CI | Quality and security | area: quality, area: devops | ✅ Done | 2026-11-18 | [MS-30](https://github.com/Habib-Amami/Microservice/issues/78) | `6c7cf3d` |
| MS-31 | Cache the Maven wrapper and retry flaky downloads | Quality and security | area: quality, area: devops | ✅ Done | 2026-11-18 | [MS-31](https://github.com/Habib-Amami/Microservice/issues/79) | `2eee6e3` |
| MS-32 | Add quality gates: JaCoCo, ESLint and Prettier | Quality and security | area: quality | ✅ Done | 2026-12-04 | [MS-32](https://github.com/Habib-Amami/Microservice/issues/80) | `d555c6d` |
| MS-33 | Add CodeQL security scanning | Quality and security | area: quality | ✅ Done | 2026-12-04 | [MS-33](https://github.com/Habib-Amami/Microservice/issues/81) | `d555c6d` |
| MS-34 | Keep Dependabot updates grouped and low-noise | Quality and security | area: quality, area: devops | ✅ Done | 2026-12-04 | [MS-34](https://github.com/Habib-Amami/Microservice/issues/82) | `2044323` |
| MS-35 | Run SonarQube and Nexus with the stack and in CI | Quality and security | area: quality, area: devops | ✅ Done | 2026-12-04 | [MS-35](https://github.com/Habib-Amami/Microservice/issues/83) | `7633814` |
| MS-36 | Reconcile documentation with the implemented stack | Documentation | area: docs | ✅ Done | 2026-11-19 | [MS-36](https://github.com/Habib-Amami/Microservice/issues/84) | `5becfc8` |

## Definition of Done used for the delivery

- Acceptance criteria were written before implementation and verified before the ticket was closed.
- The build, tests and CI quality jobs were green after each ticket landed.
- Documentation was updated when behaviour or commands changed.

