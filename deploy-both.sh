#!/bin/bash
# Dev and prod live in different Firebase projects: run both deploy scripts one after another.
set -e

cd "$(dirname "$0")"

./deploy-dev.sh
echo ""
./deploy-prod.sh

echo ""
echo "✅ Both deployments complete!"
