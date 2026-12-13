# Installation Guide

For a fresh local synthetic checkout with Git and Docker Compose v2 in PowerShell, run

```powershell
git clone --branch release/product33-final-candidate https://github.com/AzizulHakim00/Bangla-Handwritten-Answer-Assessment-Assistant.git product33-rc
Set-Location product33-rc
if (Test-Path .env) { throw "Preserve existing settings" }
$generator = [Security.Cryptography.RandomNumberGenerator]::Create()
foreach ($key in 'TEACHER_PASSWORD','MARKER_PASSWORD','MODERATOR_PASSWORD','ASSESSMENT_WORKER_TOKEN') {
  $bytes = New-Object byte[] 32
  $generator.GetBytes($bytes)
  Add-Content .env "$key=$([Convert]::ToBase64String($bytes))" -Encoding ascii
}
$generator.Dispose()
docker compose up --build -d
Start-Process http://localhost:8085/login
```

Keep .env private. Use the demo switch or the local role addresses teacher@school.local, marker@school.local and moderator@school.local with their locally generated passwords. Stop with `docker compose down`. Preserve volumes. For the restricted profile in a separate fresh installation run `docker compose -f compose.yaml -f compose.commercial.yaml up --build -d` instead. See [OCR research setup](../ocr/README.md) and [mobile client](../mobile/README.md).
