#!/usr/bin/env bash
# নতুন Release-এর ফাইল Cloudflare R2-তে তোলা, তারপর পুরনো সব মুছে শুধু সবশেষ ফাইল রাখা।
# ব্যবহার: r2-upload.sh <version> <file> [file...]
# দরকারি GitHub secret: R2_ENDPOINT, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY
set -euo pipefail
VERSION="$1"; shift
# কপি-পেস্টে চাবির শেষে নতুন লাইন বা ফাঁকা জায়গা চলে আসে, তাতে "Invalid header value" হয়; তাই ছেঁটে নেওয়া
trim() { printf '%s' "$1" | tr -d '[:space:]'; }
R2_ENDPOINT=$(trim "${R2_ENDPOINT:-}"); R2_ACCESS_KEY_ID=$(trim "${R2_ACCESS_KEY_ID:-}"); R2_SECRET_ACCESS_KEY=$(trim "${R2_SECRET_ACCESS_KEY:-}")
if [ -z "${R2_ENDPOINT:-}" ] || [ -z "${R2_ACCESS_KEY_ID:-}" ] || [ -z "${R2_SECRET_ACCESS_KEY:-}" ]; then
  echo "::error::R2-র চাবি GitHub secret-এ নেই, তাই R2-তে তোলা হলো না; ওয়েবসাইট আর অ্যাপের আপডেট আগের ভার্সনেই থাকবে।"; exit 1
fi
BUCKET="${R2_BUCKET:-smartdm-downloads}"
KEEP="SmartDM-Setup.exe SmartDM-Android.apk SmartDM-Android-32bit.apk SmartDM-mac-arm64.dmg SmartDM-mac-x64.dmg SmartDM-linux-x86_64.AppImage SmartDM-linux-amd64.deb"
export AWS_ACCESS_KEY_ID="$R2_ACCESS_KEY_ID" AWS_SECRET_ACCESS_KEY="$R2_SECRET_ACCESS_KEY" AWS_DEFAULT_REGION=auto
export AWS_REQUEST_CHECKSUM_CALCULATION=when_required AWS_RESPONSE_CHECKSUM_VALIDATION=when_required
EP="${R2_ENDPOINT%/}"
case "$EP" in https://*) ;; *) EP="https://$EP";; esac
for f in "$@"; do
  name=$(basename "$f")
  case " $KEEP " in *" $name "*) ;; *) echo "::error::$name R2-তে রাখার তালিকায় নেই"; exit 1;; esac
  echo "R2-তে তোলা হচ্ছে: $name ($(du -h "$f" | cut -f1))"
  aws s3 cp "$f" "s3://$BUCKET/$name" --endpoint-url "$EP" --only-show-errors --metadata "version=$VERSION"
done
# পুরনো বা অচেনা ফাইল মুছে ফেলা: শুধু তালিকার নামগুলো থাকবে (প্রতিটার সবশেষ ভার্সন)
aws s3api list-objects-v2 --bucket "$BUCKET" --endpoint-url "$EP" --query 'Contents[].Key' --output text | tr -d '\r' | tr '\t' '\n' | while read -r key; do
  [ -z "$key" ] || [ "$key" = "None" ] && continue
  case " $KEEP " in *" $key "*) ;; *) echo "পুরনো ফাইল মুছছি: $key"; aws s3 rm "s3://$BUCKET/$key" --endpoint-url "$EP" --only-show-errors;; esac
done
echo "R2-তে এখন আছে:"; aws s3 ls "s3://$BUCKET/" --endpoint-url "$EP"
