# Self-signed certificate for local HTTPS (do not commit the certs folder)
New-Item -ItemType Directory -Force certs | Out-Null
keytool -genkeypair -alias moodtrace -keyalg RSA -keysize 2048 -validity 365 `
  -storetype PKCS12 -keystore certs/moodtrace.p12 -storepass changeit `
  -dname "CN=localhost, O=MoodTrace" -ext "SAN=dns:localhost,ip:127.0.0.1"
