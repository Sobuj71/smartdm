#!/usr/bin/env bash
# সব বিল্ডের একই ভার্সন: tag হলে tag-এর নম্বর, নইলে package.json-এর প্রথম দুই অংশ + main-এর commit সংখ্যা।
# commit সংখ্যা শুধু বাড়ে, তাই প্রতিটি নতুন বিল্ডের ভার্সন আগেরটার চেয়ে বড়, আর অ্যাপ "নতুন ভার্সন" দেখাতে পারে।
set -euo pipefail
if [[ "${GITHUB_REF:-}" == refs/tags/v* ]]; then
  V="${GITHUB_REF_NAME#v}"
else
  BASE=$(sed -n 's/^ *"version": *"\([0-9]*\.[0-9]*\)\..*/\1/p' package.json | head -1)
  V="${BASE:-1.1}.$(git rev-list --count HEAD)"
fi
echo "SMARTDM_VERSION=$V"
