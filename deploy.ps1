docker buildx build --platform linux/arm64 -t ghcr.io/n-ry/mystica-hub/frontend:latest --push ./frontend
docker buildx build --platform linux/arm64 -t ghcr.io/n-ry/mystica-hub/backend:latest --push ./backend
docker buildx build --platform linux/arm64 -t ghcr.io/n-ry/mystica-hub/nginx:latest --push ./nginx
Write-Host "All builds and pushes are complete."
