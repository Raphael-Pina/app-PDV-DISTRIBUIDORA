$ErrorActionPreference = "Stop"
python -m PyInstaller --noconfirm --clean --windowed --name "DistribuidoraPDV" `
  --icon "app-icon.ico" `
  --add-data "app-icon.ico;." `
  --add-data "templates;templates" `
  --add-data "static;static" `
  iniciar_pdv.py
if ($LASTEXITCODE -ne 0) { throw "Falha ao gerar o executavel do Windows." }
Copy-Item -LiteralPath "emporio_pdv.db" -Destination "dist\DistribuidoraPDV\emporio_pdv.db" -Force
Write-Host "Executavel criado em dist\DistribuidoraPDV\DistribuidoraPDV.exe"
