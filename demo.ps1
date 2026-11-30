param(
    [string]$BaseUrl = 'http://localhost:8087',
    [string]$Question = 'Which 5 companies have the highest net profit margins?'
)
$ErrorActionPreference = 'Stop'

$request = @{ question = $Question }
$json = $request | ConvertTo-Json
$response = Invoke-RestMethod "$BaseUrl/api/questions" -Method Post -ContentType 'application/json; charset=utf-8' -Body ([System.Text.Encoding]::UTF8.GetBytes($json))
$response | ConvertTo-Json -Depth 8
