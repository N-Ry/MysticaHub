# dev を main に反映し、本番（mystica.jp）にデプロイする。手順は .claude/skills/deploy/SKILL.md と同じ
# IntelliJ の実行構成「Deploy to production」から呼ぶ。途中で失敗しても、もう一度実行すれば続きから進む
# Windows PowerShell 5.1 で文字化けしないように、BOM 付き UTF-8 で保存する
param([switch]$CheckOnly) # 何も変更せず、デプロイされる内容だけを表示する

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
Set-Location (Split-Path $PSScriptRoot -Parent)
# IntelliJ を起動した後に gh を入れると PATH に反映されないため、標準の場所も探す
$env:PATH += ";$env:ProgramFiles\GitHub CLI"

$site = 'https://mystica.jp'

function Write-Step($text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Write-Note($text) { Write-Host $text -ForegroundColor Yellow }

function Assert-Success($name) {
    if ($LASTEXITCODE -ne 0) { throw "コマンドが失敗しました: $name" }
}

function Read-Yes($question) { (Read-Host $question) -match '^\s*(y|yes)\s*$' }

# 条件に合う最新の実行の ID を返す。なければ 0
function Get-LatestRunId([string[]]$filter) {
    $json = gh run list --limit 1 --json databaseId @filter
    Assert-Success 'gh run list'
    $runs = $json | ConvertFrom-Json
    if ($runs) { [long]@($runs)[0].databaseId } else { [long]0 }
}

# 実行は少し遅れて作られるので、$after より新しいものが現れるまで待つ
function Wait-RunId([string]$name, [string[]]$filter, [long]$after = 0) {
    for ($i = 0; $i -lt 24; $i++) {
        $id = Get-LatestRunId $filter
        if ($id -gt $after) { return $id }
        Start-Sleep -Seconds 5
    }
    throw "GitHub Actions の実行が開始されませんでした: $name。PR にコンフリクトがないか確認してください"
}

function Wait-Build([string]$sha, [string]$event) {
    $id = Wait-RunId 'build.yml' @('--workflow', 'build.yml', '--commit', $sha, '--event', $event)
    gh run watch $id --exit-status --compact --interval 10
    if ($LASTEXITCODE -ne 0) { throw "GitHub Actions が失敗しました: $(gh run view $id --json url --jq .url)" }
}

function Get-StatusCode($path) { curl.exe -s -o NUL -m 15 -w '%{http_code}' "$site$path" }

function Initialize-GitHubCli {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
        if (-not (Read-Yes 'GitHub CLI (gh) がインストールされていません。winget でインストールしますか? (y/N)')) {
            throw 'gh が必要なため中止します'
        }
        winget install --id GitHub.cli -e --source winget
        Assert-Success 'winget install'
    }
    gh auth token --hostname github.com | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Note 'GitHub にログインしていません。ブラウザでログインを開始します'
        gh auth login --hostname github.com --git-protocol https --web
        Assert-Success 'gh auth login'
    }
}

# リポジトリは公開なので、push する前に秘密情報らしき文字列を探す。値そのものは表示しない
function Assert-NoSecret([string]$sha) {
    $patterns = [ordered]@{
        'private key'  = '-----BEGIN [A-Z ]*PRIVATE KEY-----'
        'GitHub token' = '\b(gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,})'
        'AWS key'      = '\bAKIA[0-9A-Z]{16}\b'
        'Google key'   = '\bAIza[0-9A-Za-z_-]{35}'
        'API key'      = '\bsk-[A-Za-z0-9_-]{32,}'
        'Discord token' = '\b[MNO][A-Za-z0-9_-]{23,27}\.[A-Za-z0-9_-]{6}\.[A-Za-z0-9_-]{27,}'
        'URL password' = '\b[a-z][a-z0-9+]*://[^\s/:@"''{}$]+:[^\s/@"''{}$]{6,}@'
    }
    $log = git log -p --no-color --no-ext-diff --format= "origin/dev..$sha"
    Assert-Success 'git log'
    $file = ''
    foreach ($line in $log) {
        if ($line.StartsWith('+++ ')) {
            $file = $line.Substring(4) -replace '^b/', ''
            if ($file -match '(^|/)\.env(\.(?!example$)[^/]+)?$') { $found = '.env' } else { $found = $null }
        } elseif ($line.StartsWith('+')) {
            $found = $patterns.Keys | Where-Object { $line -cmatch $patterns[$_] } | Select-Object -First 1
        } else { continue }
        if ($found) {
            throw "未プッシュのコミットに秘密情報らしきものがあります: $file ($found)。公開する前に中止します"
        }
    }
}

function Invoke-Release {
    if (-not $CheckOnly) { Initialize-GitHubCli }

    Write-Step 'デプロイ内容を確認しています'
    git fetch --quiet origin
    Assert-Success 'git fetch'
    # 確認の後に別の作業でコミットが増えても混ざらないように、ここで SHA を固定する
    $devSha = git rev-parse dev
    Assert-Success 'git rev-parse'
    $mainSha = git rev-parse origin/main
    Assert-Success 'git rev-parse'
    $commits = @(git log --format='%h %s' "origin/main..$devSha")
    Assert-Success 'git log'
    $sha = if ($commits.Count) { $devSha } else { $mainSha }

    # 前回のデプロイが途中で失敗していても差分を取りこぼさないように、最後に成功したデプロイと比べる
    $base = $mainSha
    if (Get-Command gh -ErrorAction SilentlyContinue) {
        $last = gh run list --workflow deploy.yml --status success --limit 1 --json headSha --jq '.[].headSha'
        if ($LASTEXITCODE -eq 0 -and $last) { $base = $last }
    }
    $files = @(git diff --name-only $base $sha)
    Assert-Success 'git diff'

    $backend = [bool]($files -match '^(backend/|docker-compose\.yml$)')
    $frontend = [bool]($files -match '^(frontend/|docker-compose\.yml$)')
    $default = if ($backend -and $frontend) { 'all' } elseif ($backend) { 'backend' } else { 'frontend' }
    $schema = @($files -match '^backend/src/main/java/.*/model/|^backend/src/main/resources/.*\.sql$')

    if ($commits.Count) {
        Write-Host "main にまだ入っていないコミット: $($commits.Count)"
        $commits | ForEach-Object { Write-Host "  $_" }
        Assert-NoSecret $devSha
    } else {
        Write-Host '新しいコミットはありません。現在の main をデプロイします'
    }
    $uncommitted = @(git status --porcelain).Count
    if ($uncommitted) { Write-Note "コミットされていない変更が $uncommitted 件あります。これらはデプロイに含まれません" }
    if ($schema.Count) {
        Write-Note 'DB の構造を変更する可能性のあるファイルが変更されています。起動時に適用され、以前のバージョンに戻しても元に戻りません'
        $schema | ForEach-Object { Write-Host "  $_" }
    }
    if ($CheckOnly) {
        Write-Host "更新する対象: $default"
        Write-Host '確認のみのため、ここで終了します'
        return
    }

    do {
        $target = (Read-Host "更新する対象: frontend / backend / all (Enter で $default)").Trim().ToLower()
        if (-not $target) { $target = $default }
        $valid = $target -in 'frontend', 'backend', 'all'
        if (-not $valid) { Write-Note 'frontend, backend, all のいずれかを入力してください' }
    } until ($valid)
    $updatesBackend = $target -ne 'frontend'
    if ($updatesBackend) {
        Write-Note 'backend を更新すると Minecraft も停止します。自動では再起動しません'
    }
    if (($updatesBackend -and $schema.Count -and -not (Read-Yes 'DB のバックアップは取得済みですか? (y/N)')) -or
        -not (Read-Yes 'この内容で本番 (mystica.jp) にデプロイしますか? (y/N)')) {
        Write-Host 'キャンセルしました。何も変更していません'
        return
    }

    if ($commits.Count) {
        Write-Step 'dev をプッシュしています'
        git push origin "${devSha}:refs/heads/dev"
        Assert-Success 'git push'

        Write-Step 'PR を作成し、CI の完了を待っています'
        $pr = gh pr list --base main --head dev --state open --json number --jq '.[].number'
        Assert-Success 'gh pr list'
        if (-not $pr) {
            $body = [IO.Path]::GetTempFileName()
            try {
                [IO.File]::WriteAllLines($body, [string[]]($commits | ForEach-Object { "- $_" }))
                gh pr create --base main --head dev --title "dev を main に反映（$($commits.Count) 件）" --body-file $body
                Assert-Success 'gh pr create'
            } finally { Remove-Item $body }
            $pr = gh pr list --base main --head dev --state open --json number --jq '.[].number'
            Assert-Success 'gh pr list'
        }
        Wait-Build $devSha 'pull_request'

        Write-Step 'main にマージしています'
        gh pr merge $pr --merge --match-head-commit $devSha
        Assert-Success 'gh pr merge'
        $sha = gh pr view $pr --json mergeCommit --jq .mergeCommit.oid
        Assert-Success 'gh pr view'
    }

    Write-Step 'イメージのビルドを待っています'
    Wait-Build $sha 'push'

    $force = 'false'
    while ($true) {
        Write-Step "本番にデプロイしています ($target)"
        $filter = @('--workflow', 'deploy.yml', '--event', 'workflow_dispatch')
        $before = Get-LatestRunId $filter
        gh workflow run deploy.yml --ref main -f "target=$target" -f "tag=$sha" -f "force=$force"
        Assert-Success 'gh workflow run'
        $id = Wait-RunId 'deploy.yml' $filter $before
        gh run watch $id --exit-status --compact --interval 5
        if ($LASTEXITCODE -eq 0) { break }

        $blocked = (gh run view $id --log-failed) -match 'Minecraft が稼働中です'
        if (-not $blocked -or $force -eq 'true') {
            throw "GitHub Actions が失敗しました: $(gh run view $id --json url --jq .url)"
        }
        Write-Note 'Minecraft が稼働中のため、デプロイは中止されました'
        $answer = Read-Host 'ワールドを保存して Minecraft を停止し、デプロイを続けますか? プレイヤーは切断されます。続けるには force と入力してください (Enter でキャンセル)'
        if ($answer.Trim() -ne 'force') {
            Write-Host 'デプロイをキャンセルしました。Minecraft を停止してから再度実行すると、デプロイの手順から再開します'
            exit 1
        }
        $force = 'true'
    }

    Write-Step '本番の動作を確認しています'
    $ok = $true
    foreach ($check in @(@('/', '200'), @('/api/auth/me', '403'))) {
        $code = Get-StatusCode $check[0]
        $result = if ($code -eq $check[1]) { 'OK' } else { $ok = $false; 'NG' }
        Write-Host "$result $($check[0]) ($code)"
    }
    if (-not $ok) { throw 'デプロイは完了しましたが、本番が期待どおりに応答していません' }
    Write-Host "デプロイが完了しました: $target ($sha)" -ForegroundColor Green
    if ($updatesBackend) { Write-Note 'Minecraft は停止しています。必要に応じてサイトから起動してください' }
}

try {
    Invoke-Release
} catch {
    Write-Host "`n$($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
