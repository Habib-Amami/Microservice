#!/usr/bin/env bash
# One-command smoke test for the full Docker Compose demo stack.
#
#   scripts/smoke.sh [options]
#
# Options:
#   --base URL           Gateway API base (default http://localhost:8080/api)
#   --payment URL        Payment service base (default http://localhost:8087)
#   --keep               keep the settlement and CQRS rows created by the test
#   --skip-settlements   skip the settlement write flow
#   --skip-cqrs          skip the CQRS create/archive flow
#   -h, --help           show this help
#
# The read section checks the 19 Gateway routes and the expected 404s. The
# settlement section exercises idempotent create, replay, conflict, the balance
# cap, soft reversal and reconciliation on the seeded invoice 2 (14.5
# outstanding). The CQRS section exercises create, query, archive and conflict.
# Test rows are removed through MySQL at the end unless --keep is given, so a
# pristine seed stays pristine and the script can run repeatedly.
#
# Requires curl, jq and an already running stack. Docker is only used for cleanup.
# Expects the pristine demo seed; run
#   scripts/compose-stack.sh reset && scripts/compose-stack.sh up && scripts/compose-stack.sh seed
# first if the baseline check fails.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

BASE="http://localhost:8080/api"
HEALTH="http://localhost:8080/actuator/health"
PAYMENT="http://localhost:8087"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-achat-mysql}"
DB_PASSWORD="${DB_PASSWORD:-root}"
KEEP=0
SKIP_SETTLEMENTS=0
SKIP_CQRS=0
PASS=0
FAIL=0
SID=""
CID=""

while [ $# -gt 0 ]; do
  case "$1" in
    --base)            BASE="${2:?--base needs a value}"; shift 2 ;;
    --payment)         PAYMENT="${2:?--payment needs a value}"; shift 2 ;;
    --keep)            KEEP=1; shift ;;
    --skip-settlements) SKIP_SETTLEMENTS=1; shift ;;
    --skip-cqrs)       SKIP_CQRS=1; shift ;;
    -h|--help)         sed -n '2,27p' "$0"; exit 0 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
done

GREEN=$'\033[1;32m'
RED=$'\033[1;31m'
BLUE=$'\033[1;34m'
YELLOW=$'\033[1;33m'
RESET=$'\033[0m'

section() { printf '\n%s== %s ==%s\n' "$BLUE" "$*" "$RESET"; }
pass()    { PASS=$((PASS + 1)); printf '  %sok%s   %s\n' "$GREEN" "$RESET" "$*"; }
fail()    { FAIL=$((FAIL + 1)); printf '  %sFAIL%s %s\n' "$RED" "$RESET" "$*" >&2; }
warn()    { printf '%sWARN%s %s\n' "$YELLOW" "$RESET" "$*" >&2; }

# check DESCRIPTION EXPECTED ACTUAL
check() {
  if [ "$2" = "$3" ]; then
    pass "$1 ($3)"
  else
    fail "$1: expected '$2', got '$3'"
  fi
}

# status METHOD URL [BODY] [EXTRA curl args...]
status() {
  local method="$1" url="$2" body="${3:-}"
  if [ $# -ge 3 ]; then shift 3; else shift $#; fi
  if [ -n "$body" ]; then
    curl -s -o /tmp/smoke-body.json -w '%{http_code}' -X "$method" "$url" \
      -H 'Content-Type: application/json' "$@" -d "$body"
  else
    curl -s -o /tmp/smoke-body.json -w '%{http_code}' -X "$method" "$url" "$@"
  fi
}

# num_eq A B -> true when both parse as the same number.
num_eq() { awk -v a="$1" -v b="$2" 'BEGIN { exit !(a + 0 == b + 0) }'; }

# check_num DESCRIPTION EXPECTED ACTUAL
check_num() {
  if num_eq "$2" "$3"; then
    pass "$1 ($3)"
  else
    fail "$1: expected '$2', got '$3'"
  fi
}

# json FIELD
json_field() { jq -r "$1" /tmp/smoke-body.json; }

# get_json URL JQ_FILTER
get_json() { curl -s "$1" | jq -r "$2"; }

require_tools() {
  command -v curl >/dev/null 2>&1 || { echo "curl is required" >&2; exit 2; }
  command -v jq   >/dev/null 2>&1 || { echo "jq is required" >&2; exit 2; }
}

# SQL EXPRESSION -> runs against the demo MySQL when Docker is available.
sql() {
  command -v docker >/dev/null 2>&1 || return 1
  docker inspect "$MYSQL_CONTAINER" >/dev/null 2>&1 || return 1
  docker exec "$MYSQL_CONTAINER" mysql -uroot -p"$DB_PASSWORD" -N -e "$1" 2>/dev/null
}

cleanup() {
  [ "$KEEP" -eq 1 ] && { warn "--keep: leaving smoke-test rows in place"; return; }

  local cleaned=0
  if [ -n "$SID" ] && [[ "$SID" =~ ^[0-9]+$ ]]; then
    if sql "DELETE FROM payment_db.settlements WHERE id_reglement = $SID;"; then
      cleaned=1
      pass "cleanup removed settlement #$SID"
    fi
  fi
  if [ -n "$CID" ] && [[ "$CID" =~ ^[0-9a-fA-F-]+$ ]]; then
    if sql "DELETE FROM procurement_db.invoice_projection_lines WHERE invoice_id = '$CID'; DELETE FROM procurement_db.invoice_projections WHERE id = '$CID';"; then
      cleaned=1
      pass "cleanup removed CQRS projection $CID"
    fi
  fi
  if [ "$cleaned" -eq 0 ] && [ -n "$SID$CID" ]; then
    warn "could not clean test rows (is Docker running?); reset/seed before the next run"
  fi
}

trap cleanup EXIT

require_tools

# Wait until the Gateway routes and the payment service answer, so a smoke run
# started right after `up` or after a load-balancing restore is not flaky.
wait_ready() {
  local i code rec
  for i in $(seq 1 60); do
    code=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/produits" 2>/dev/null || echo 000)
    rec=$(curl -s -o /dev/null -w '%{http_code}' \
      "$PAYMENT/internal/v1/settlements/reconciliation?startDate=2025-01-01&endDate=2025-12-31" \
      2>/dev/null || echo 000)
    if [ "$code" = "200" ] && [ "$rec" = "200" ]; then return 0; fi
    sleep 2
  done
  return 1
}

# ------------------------------------------------------------------ baseline
section "Stack health"
check "gateway health" 200 "$(status GET "$HEALTH")"

section "Waiting for services"
if wait_ready; then
  pass "gateway routes and payment-service are serving"
else
  fail "services did not become ready within 120s"
  printf 'Start the stack first: scripts/compose-stack.sh up && scripts/compose-stack.sh seed\n' >&2
  exit 1
fi

section "Pristine seed baseline"
ALL_SETTLEMENTS=$(curl -s "$BASE/reglements?includeReversed=true")
ALL_COUNT=$(echo "$ALL_SETTLEMENTS" | jq 'length')
ALL_ACTIVE=$(echo "$ALL_SETTLEMENTS" | jq '[.[] | select(.status == "ACTIVE")] | length')
ALL_REVERSED=$(echo "$ALL_SETTLEMENTS" | jq '[.[] | select(.status == "REVERSED")] | length')
BASE_REVENUE=$(get_json "$BASE/reglements/revenue?startDate=2025-01-01&endDate=2025-12-31" '.')
REC=$(curl -s "$PAYMENT/internal/v1/settlements/reconciliation?startDate=2025-01-01&endDate=2025-12-31")
REC_INVOICED=$(echo "$REC" | jq -r '.invoiceTotal')
REC_SETTLED=$(echo "$REC" | jq -r '.settledTotal')
REC_OUTSTANDING=$(echo "$REC" | jq -r '.outstandingTotal')

if [ "$ALL_COUNT" != "2" ] || [ "$ALL_ACTIVE" != "2" ] || [ "$ALL_REVERSED" != "0" ] \
   || ! num_eq "$BASE_REVENUE" 87.5 || ! num_eq "$REC_INVOICED" 102 \
   || ! num_eq "$REC_SETTLED" 87.5 || ! num_eq "$REC_OUTSTANDING" 14.5; then
  printf '%sERROR%s expected the pristine demo seed (2 active settlements, revenue 87.5,\n' "$RED" "$RESET" >&2
  printf 'reconciliation 102.0 / 87.5 / 14.5), got %s settlements (%s active, %s reversed),\n' \
    "$ALL_COUNT" "$ALL_ACTIVE" "$ALL_REVERSED" >&2
  printf 'revenue %s and reconciliation %s / %s / %s.\n' \
    "$BASE_REVENUE" "$REC_INVOICED" "$REC_SETTLED" "$REC_OUTSTANDING" >&2
  printf 'Run: scripts/compose-stack.sh reset && scripts/compose-stack.sh up && scripts/compose-stack.sh seed\n' >&2
  exit 1
fi
pass "2 active settlements, revenue 87.5, reconciliation 102.0 / 87.5 / 14.5"

# ---------------------------------------------------------------- read routes
section "Gateway routes (19 expected 200)"
while IFS='|' read -r label path; do
  [ -z "$label" ] && continue
  check "$label" 200 "$(status GET "$BASE$path")"
done <<'ROUTES'
GET /produits|/produits
GET /produits/1|/produits/1
GET /categories-produits|/categories-produits
GET /stocks|/stocks
GET /stocks/1|/stocks/1
GET /fournisseurs|/fournisseurs
GET /fournisseurs/1|/fournisseurs/1
GET /secteurs-activite|/secteurs-activite
GET /operateurs|/operateurs
GET /operateurs/1|/operateurs/1
GET /facture/retrieve-all-factures|/facture/retrieve-all-factures
GET /facture/retrieve-facture/1|/facture/retrieve-facture/1
GET /facture/getFactureByFournisseur/1|/facture/getFactureByFournisseur/1
GET /cqrs/factures|/cqrs/factures
GET /reglements|/reglements
GET /reglements/1|/reglements/1
GET /reglements/facture/1|/reglements/facture/1
GET /reglements/revenue|/reglements/revenue?startDate=2025-01-01&endDate=2025-12-31
GET recovery rate|/facture/pourcentageRecouvrement/2025-01-01/2025-12-31
ROUTES

section "Expected 404s"
check "unknown product" 404 "$(status GET "$BASE/produits/99999")"
check "unknown settlement" 404 "$(status GET "$BASE/reglements/99999")"
check "internal API rejected by gateway" 404 \
  "$(status GET "$BASE/internal/v1/settlements/revenue?startDate=2025-01-01&endDate=2025-12-31")"

section "Reporting (direct payment-service)"
check "internal reconciliation" 200 \
  "$(status GET "$PAYMENT/internal/v1/settlements/reconciliation?startDate=2025-01-01&endDate=2025-12-31")"
check "public reconciliation via gateway" 200 \
  "$(status GET "$BASE/reglements/reconciliation?startDate=2025-01-01&endDate=2025-12-31")"
check_num "public reconciliation invoiced total" 102 "$(json_field '.invoiceTotal')"
check_num "public reconciliation outstanding total" 14.5 "$(json_field '.outstandingTotal')"

# ----------------------------------------------------------- settlement flow
if [ "$SKIP_SETTLEMENTS" -eq 0 ]; then
  section "Settlement flow (invoice 2, 14.5 outstanding)"
  KEY="smoke-settle-$(date +%s)-$$"
  PAYLOAD='{"montantPaye":10,"montantRestant":4.5,"payee":false,"dateReglement":"2025-02-11","factureId":2}'

  check "create is 201" 201 "$(status POST "$BASE/reglements" "$PAYLOAD" -H "Idempotency-Key: $KEY")"
  SID=$(json_field '.idReglement')
  if ! [[ "$SID" =~ ^[0-9]+$ ]]; then
    fail "settlement create returned no numeric id; skipping remaining settlement checks"
  else
    check "created status" ACTIVE "$(json_field '.status')"

    check "replay is 200" 200 "$(status POST "$BASE/reglements" "$PAYLOAD" -H "Idempotency-Key: $KEY")"
    check "replay returns the same id" "$SID" "$(json_field '.idReglement')"

    check "key reuse with another payload is 409" 409 \
      "$(status POST "$BASE/reglements" \
        '{"montantPaye":5,"montantRestant":4.5,"payee":false,"dateReglement":"2025-02-11","factureId":2}' \
        -H "Idempotency-Key: $KEY")"

    check "overpay is 409" 409 \
      "$(status POST "$BASE/reglements" \
        '{"montantPaye":15.01,"montantRestant":0,"payee":false,"dateReglement":"2025-02-12","factureId":2}')"

    check "reversal is 204" 204 "$(status DELETE "$BASE/reglements/$SID")"
    check "second reversal is 409" 409 "$(status DELETE "$BASE/reglements/$SID")"
    status GET "$BASE/reglements/$SID" >/dev/null
    check "reversed status" REVERSED "$(json_field '.status')"
    check "reversed timestamp is set" true "$(json_field '.reversedAt != null')"

    check "default list hides reversed" false \
      "$(get_json "$BASE/reglements" "[.[] | select(.idReglement == $SID)] | length > 0")"
    check "includeReversed shows reversed" true \
      "$(get_json "$BASE/reglements?includeReversed=true" "[.[] | select(.idReglement == $SID)] | length > 0")"

    check_num "revenue ignores reversed" 87.5 \
      "$(get_json "$BASE/reglements/revenue?startDate=2025-01-01&endDate=2025-12-31" '.')"
    check_num "reconciliation ignores reversed" 87.5 \
      "$(get_json "$PAYMENT/internal/v1/settlements/reconciliation?startDate=2025-01-01&endDate=2025-12-31" '.settledTotal')"
  fi
else
  warn "--skip-settlements: settlement flow skipped"
fi

# ---------------------------------------------------------------- CQRS flow
if [ "$SKIP_CQRS" -eq 0 ]; then
  section "CQRS flow (Axon command + query)"
  check "create is 202" 202 \
    "$(status POST "$BASE/cqrs/factures" \
      '{"montantRemise":0,"montantFacture":0,"dateCreationFacture":"2026-06-01","dateDerniereModificationFacture":"2026-06-01","fournisseurId":1,"archivee":false,"lignes":[{"produitId":1,"qteCommandee":2,"pourcentageRemise":5,"montantRemise":0,"prixTotalDetail":0}]}')"
  CID=$(json_field '.id')
  if ! [[ "$CID" =~ ^[0-9a-fA-F-]+$ ]]; then
    fail "CQRS create returned no id; skipping remaining CQRS checks"
  else
    check "query by id is 200" 200 "$(status GET "$BASE/cqrs/factures/$CID")"
    check "archive is 204" 204 "$(status PUT "$BASE/cqrs/factures/$CID/archive")"
    check "second archive is 409" 409 "$(status PUT "$BASE/cqrs/factures/$CID/archive")"
    check "unknown id is 404" 404 "$(status GET "$BASE/cqrs/factures/unknown-id")"
    check "list is 200" 200 "$(status GET "$BASE/cqrs/factures")"
  fi
else
  warn "--skip-cqrs: CQRS flow skipped"
fi

# -------------------------------------------------------------------- result
section "Result"
if [ "$FAIL" -ne 0 ]; then
  printf '%s%d check(s) failed, %d passed.%s\n' "$RED" "$FAIL" "$PASS" "$RESET" >&2
  exit 1
fi
printf '%sAll %d checks passed.%s\n' "$GREEN" "$PASS" "$RESET"
