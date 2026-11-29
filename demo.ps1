param([string]$BaseUrl = 'http://localhost:8087', [switch]$Ask, [string]$ReportId, [string]$Question = 'Why did revenue increase? Explain revenue growth and net profit margin too.')
$ErrorActionPreference = 'Stop'
$json = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'examples\report.json') -Raw -Encoding utf8
$report = $json | ConvertFrom-Json

Write-Host 'Java-calculated ratios:'
if ($ReportId) {
    $existingReport = Invoke-RestMethod "$BaseUrl/api/reports/$ReportId"
    $metrics = $existingReport.metrics
} else {
    $metrics = Invoke-RestMethod "$BaseUrl/api/analysis" -Method Post -ContentType 'application/json; charset=utf-8' -Body ($report.financials | ConvertTo-Json)
}
$metrics | ConvertTo-Json -Depth 5

if ($Ask) {
    if (-not $ReportId) {
        Write-Host 'Saving the report and creating embeddings...'
        $saved = Invoke-RestMethod "$BaseUrl/api/reports" -Method Post -ContentType 'application/json; charset=utf-8' -Body ([System.Text.Encoding]::UTF8.GetBytes($json))
        $ReportId = $saved.id
    }
    Write-Host "Report ID: $ReportId"
    $question = @{ question = $Question } | ConvertTo-Json
    $answer = Invoke-RestMethod "$BaseUrl/api/reports/$ReportId/questions" -Method Post -ContentType 'application/json; charset=utf-8' -Body ([System.Text.Encoding]::UTF8.GetBytes($question))
    $answer | ConvertTo-Json -Depth 8
}
