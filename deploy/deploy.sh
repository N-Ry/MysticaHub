#!/usr/bin/env bash
# サーバー上で実行する。使い方: deploy.sh <all|frontend|backend> <イメージのタグ> <Minecraft 稼働中でも続けるか true|false>
# 標準入力: GHCR からイメージを取得するための一時トークン
# 注意: Actions のログに残るため、コンテナのログや .env は出力しない
set -euo pipefail

target=$1
tag=$2
force=$3
new=$(cd "$(dirname "$0")" && pwd)
app="$HOME/mystica-hub"
IFS= read -r token || true

case $target in
  all) services=(frontend backend) ;;
  frontend|backend) services=("$target") ;;
  *) echo "不明な対象: $target"; exit 1 ;;
esac
[[ $tag =~ ^[A-Za-z0-9_][A-Za-z0-9._-]{0,127}$ ]] || { echo "タグの形式が不正です"; exit 1; }

cd "$app"
# Minecraft の本体は minecraft-servers/ に置く。前は server.jar を 1 つだけ置いていたため、最初に一度だけ移す
if [ ! -d minecraft-servers ]; then
  [ -f server.jar ] || { echo "$app/server.jar がありません"; exit 1; }
  mkdir minecraft-servers
  cp -p server.jar minecraft-servers/imported.jar
fi

if [ "$target" != frontend ] && [ "$force" != true ]; then
  # server.jar は、前の形で動いている Minecraft
  if docker top mystica-hub-backend -eo pid,args 2>/dev/null | grep -qE 'server\.jar|/app/minecraft/servers/'; then
    echo "Minecraft が稼働中です。先に停止するか、稼働中でも続ける設定で実行してください"
    exit 1
  fi
fi

# 更新しない側は、今のタグのままにする
for s in "${services[@]}"; do export "${s^^}_TAG=$tag"; done

compose_new=(docker compose --project-directory "$app" -f "$new/docker-compose.yml")
"${compose_new[@]}" config -q
# ログイン情報はサーバーに残さない
docker_config=$(mktemp -d)
trap 'rm -rf "$docker_config"' EXIT
printf '%s' "$token" | DOCKER_CONFIG="$docker_config" docker login ghcr.io -u github-actions --password-stdin > /dev/null 2>&1 \
  || { echo "GHCR にログインできません"; exit 1; }

# サーバーにあるタグは取得しない（before-ci のような手元だけのタグにも戻せるように）
DOCKER_CONFIG="$docker_config" "${compose_new[@]}" pull --policy missing "${services[@]}"

cp docker-compose.yml docker-compose.yml.prev
cp nginx/nginx.conf nginx.conf.prev
cp "$new/docker-compose.yml" docker-compose.yml

docker compose up -d --no-deps "${services[@]}"

for s in "${services[@]}"; do
  key="${s^^}_TAG"
  if grep -q "^$key=" .env; then
    sed -i "s/^$key=.*/$key=$tag/" .env
  else
    printf '\n%s=%s\n' "$key" "$tag" >> .env
  fi
done

# nginx.conf は 1 ファイルだけマウントしているので、置き換えずに中身を書き換える
sudo tee nginx/nginx.conf < "$new/nginx.conf" > /dev/null
if ! docker exec mystica-hub-nginx nginx -t; then
  sudo tee nginx/nginx.conf < nginx.conf.prev > /dev/null
  echo "nginx の設定に誤りがあるため、設定を元に戻しました"
  docker exec mystica-hub-nginx nginx -s reload
  exit 1
fi
# コンテナを作り直すと IP が変わることがあるので、必ず読み込み直す
docker exec mystica-hub-nginx nginx -s reload

check() {
  local code
  for _ in $(seq 60); do
    code=$(curl -s -o /dev/null -m 5 -w '%{http_code}' --resolve mystica.jp:443:127.0.0.1 "https://mystica.jp$1" || true)
    # ログイン前の API は 4xx でよい。5xx と接続失敗は起動できていない
    if [[ $code =~ ^[234] ]]; then echo "OK $1 ($code)"; return 0; fi
    sleep 3
  done
  echo "NG $1 ($code)"
  return 1
}
check /
check /api/auth/me
docker compose ps
