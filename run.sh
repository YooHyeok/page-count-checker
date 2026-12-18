#!/bin/bash
# 서버에서 DRM 복호화 → 3단계(PDF 변환) → 4단계(엑셀)를 이어서 실행한다
cd "$(dirname "$0")" || exit 1
API="${API:-http://$(hostname -I | awk '{print $1}'):58080/file}"
IMAGE="${IMAGE:-delma_studio-backend:latest}"
DEC=work/stage2-dec
FAIL=0

echo "== DRM 복호화"
for f in work/stage2-filter/*/*; do
  ext=$(basename "$(dirname "$f")")
  out="$DEC/$ext/$(basename "$f")"
  [ -f "$out" ] && continue
  mkdir -p "$DEC/$ext"
  code=$(curl -s -o "$DEC/tmp" -w '%{http_code}' -F "file=@\"$f\";filename=\"a.$ext\"" "$API/api/v3/drm/decrypt/stream")
  if [ "$code" = 200 ]; then
    mv "$DEC/tmp" "$out"
    echo "복호화 성공: $f"
  else
    FAIL=$((FAIL + 1))
    echo "복호화 실패($code): $f"
  fi
done

# 복호화한 폴더를 컨테이너 안에서 stage2-filter 로 보이게 한다 — 원본 폴더는 그대로 둔다
run_stage() {
  docker run --rm -u root -e TZ=Asia/Seoul -v "$PWD:/app" -v "$PWD/$DEC:/app/work/stage2-filter" -w /app \
    --entrypoint java "$IMAGE" -jar build/libs/page-count-checker.jar "$1"
}
echo "== 3단계 PDF 변환"
run_stage convert || exit 1
echo "== 4단계 엑셀"
run_stage report || exit 1
echo "== 완료: work/result (복호화 실패 ${FAIL}개는 결과에서 빠짐)"
