#!/usr/bin/env bash
set -euo pipefail

set -a
source .env
set +a

set +e
timeout 600s ./mvnw -q -Dtest=LivePolicyDrivenAutoExecutionVerificationTest test >/tmp/live_policy_auto_execution.log 2>&1
status=$?
set -e

printf '%s' "$status" >/tmp/live_policy_auto_execution.exit
exit "$status"
