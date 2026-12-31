param([string]$UserPassword = 'password', [string]$AdminPassword = 'admin', [int]$GatewayPort = 8080)
$ErrorActionPreference = 'Stop'
$gateway = "http://localhost:$GatewayPort"
$url = "$gateway/api/service-categories"
function Get-DemoHeaders($username, $password) {
    $token = Invoke-RestMethod -Method Post -Uri 'http://localhost:4200/realms/autoworld/protocol/openid-connect/token' -Body @{
        username = $username
        password = $password
        grant_type = 'password'
        client_id = 'autoworld-client'
    }
    return @{Authorization = "Bearer $($token.access_token)"}
}
function Test-DemoResponse($method, $uri, $headers, $body, $expected) {
    $options = @{Method=$method; Uri=$uri; Headers=$headers; UseBasicParsing=$true; TimeoutSec=30}
    if ($body) {
        $options.Body = $body
        $options.ContentType = 'application/json'
    }
    $result = $null
    try {
        $result = Invoke-WebRequest @options
        $code = [int]$result.StatusCode
    } catch {
        if (!$_.Exception.Response) { throw }
        $code = [int]$_.Exception.Response.StatusCode
    }
    if ($code -ne $expected) { throw "$method $uri returned $code, expected $expected" }
    Write-Host "$code $method $uri"
    if ($result -and $result.Content) { return ($result.Content | ConvertFrom-Json) }
}
$docs = Invoke-RestMethod "$gateway/repair-maintenance/v3/api-docs"
if (!$docs.paths.'/api/service-categories') { throw 'MS3 category route missing from OpenAPI' }
Write-Host "OpenAPI paths $(@($docs.paths.PSObject.Properties).Count)"
if (!$docs.components.securitySchemes) { Write-Warning 'Missing OpenAPI security schemes' }
$user = Get-DemoHeaders 'user' $UserPassword
$admin = Get-DemoHeaders 'admin' $AdminPassword
Test-DemoResponse GET $url @{} $null 401
Test-DemoResponse POST $url $user '{}' 403
Test-DemoResponse POST $url $admin '{}' 400
$name = 'Demo-' + [guid]::NewGuid().ToString('N').Substring(0,8)
$item = Test-DemoResponse POST $url $admin (@{name=$name} | ConvertTo-Json) 201
$id = [guid]::Parse($item.id)
$path = "$url/$id"
try {
    $read = Test-DemoResponse GET $path $user $null 200
    if ($read.name -ne $name) { throw 'Unexpected category' }
    $updated = Test-DemoResponse PUT $path $admin (@{name="$name-v2"} | ConvertTo-Json) 200
    if ($updated.name -ne "$name-v2") { throw 'Update failed' }
} finally {
    Test-DemoResponse DELETE $path $admin $null 204
}
Test-DemoResponse GET $path $user $null 404
$ports = 1..8 | ForEach-Object {
    $response = Invoke-WebRequest "$gateway/api/garage-services" -Headers $user -UseBasicParsing
    $response.Headers['X-Instance-Port']
}
Write-Host "MS3 ports $($ports -join ' -> ')"
if ('8083' -notin $ports -or '8093' -notin $ports) { Write-Warning 'Both MS3 instances were not observed' }
