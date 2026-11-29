foreach ($port in @(8761,8080,8082,8086,8083,8084,8085)) {
 try { $r=Invoke-RestMethod "http://localhost:$port/actuator/health" -TimeoutSec 5; Write-Host "$port $($r.status)" } catch { Write-Host "$port unavailable: $($_.Exception.Message)" }
}
