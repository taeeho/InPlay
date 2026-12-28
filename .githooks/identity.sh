# 저장소 밖에 둔 noreply 주소가 기존 허용 주소와 같은지 확인한다.
OK_EMAIL=$(git config --local --get user.email)
if [ "$(printf '%s' "$OK_EMAIL" | git hash-object --stdin)" != "a106cfbc535ce716b48947a34ff36cff76f557da" ]; then
  echo "저장소의 user.email을 허용된 GitHub noreply 주소로 설정하라." >&2
  return 1
fi
