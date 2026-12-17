# WiFiAuditor

Aplicativo Android nativo para **auditoria de segurança de redes Wi-Fi próprias** (ou com autorização expressa),
com interface escura em azul-marinho e verde, painel com pontuação e relatórios técnicos.

Kotlin · Jetpack Compose · Material Design 3 · Gradle Kotlin DSL · minSdk 26 · targetSdk 36

## Módulos funcionais

| # | Módulo | Onde | Como funciona |
|---|--------|------|---------------|
| 1 | Painel com pontuação de segurança | `feature/dashboard` | Medidor 0–100 com nota A–F, indicadores, gráfico de rosca (segurança das redes próximas), barras de ocupação de canais 2,4 GHz e principais achados. |
| 2 | Scanner de redes Wi-Fi | `data/wifi`, `feature/networks` | `WifiManager.startScan()` + broadcast `SCAN_RESULTS_AVAILABLE_ACTION`, com fallback para o cache quando o Android limita escaneamentos. Filtros e ordenação. |
| 3 | Identificação WPA2/WPA3 etc. | `core/security` | Interpreta `ScanResult.capabilities` (`[RSN-PSK+SAE-CCMP][MFPR][WPS]`…) e, no Android 13+, `getSecurityTypes()`. Detecta Aberta, WEP, WPA/TKIP, WPA2-Personal/Enterprise, transição WPA2/WPA3, WPA3-SAE, WPA3-Enterprise (192 bits), OWE, WAPI, WPS, PMF, cifras e modo misto. |
| 4 | Força de senha / entropia | `core/password`, `feature/password` | Entropia por força bruta e efetiva (penaliza senhas comuns, palavras de dicionário, leet, sequências, repetições, padrões de teclado, anos), validação WPA e tempo estimado de quebra (GPU, rig, nuvem; WPA3 só online). Gerador com `SecureRandom`. **Sem armazenamento.** |
| 5 | Scanner de dispositivos | `data/network/LanScanner` | Varre a sub-rede (limitada a /24) com ICMP e conexões TCP (aceita ou recusada = host ativo), DNS reverso e tabela ARP quando disponível. |
| 6 | Gateway e informações da rede | `data/network/NetworkInfoProvider` | `ConnectivityManager`/`LinkProperties`: gateway, DHCP, IPv4/IPv6, máscara, DNS, DNS privado, MTU, padrão Wi-Fi, frequência, velocidade, tipo de segurança atual (Android 12+), portal cativo. |
| 7 | Configurações inseguras e exposição de serviços | `LanScanner`, `SsdpDiscovery`, `core/net/PortCatalog` | 21 portas sensíveis (Telnet, FTP, SMB, RDP, ADB, TR-069, VNC, MQTT…) no gateway e nos dispositivos, coleta de banners, painel web sem HTTPS, Basic Auth sem TLS e UPnP IGD via SSDP. |
| 8 | Relatório | `core/audit`, `feature/report` | Achados por categoria com severidade, evidência e recomendação; exportação em Markdown (compartilhar/copiar). |
| 9 | Simulações locais | `core/simulation`, `feature/simulation` | Ataque de dicionário offline contra a senha digitada (com benchmark real de PBKDF2-SHA1 4096 no aparelho), força bruta, PIN WPS, resistência a desautenticação (teórica, por PMF) e detecção passiva de AP gêmeo/downgrade. |

## Princípios éticos e de privacidade

- Não realiza ataques contra redes de terceiros. Não captura handshakes ou credenciais e não envia quadros de desautenticação.
- Varredura ativa (hosts/portas) exige confirmação explícita de que a rede é sua ou autorizada, e só aceita endereços privados (RFC 1918/CGNAT).
- Senhas ficam somente em memória volátil da tela, são apagadas ao sair; `FLAG_SECURE` bloqueia capturas de tela. Nada é persistido; backup desativado.
- As simulações rodam apenas no aparelho, sobre dados fornecidos pelo usuário ou coletados passivamente.

## Permissões e limitações do Android tratadas

- `ACCESS_FINE_LOCATION` (+ `NEARBY_WIFI_DEVICES` no Android 13+) para resultados de escaneamento e SSID/BSSID; serviço de localização precisa estar ativo. O app explica o motivo, trata negação e negação permanente (atalho para Configurações) e reavalia ao voltar para o app.
- Throttling de escaneamento (4 a cada 2 min no Android 9+): exibe o cache com aviso.
- SSID oculto pelo sistema sem permissão; no Android 12+ usa `NetworkCallback` com `FLAG_INCLUDE_LOCATION_INFO`.
- Tabela ARP bloqueada no Android 10+ (MAC indisponível); ICMP bruto indisponível (usa sondagem TCP).
- PMF em WPA2 nem sempre é anunciado pela API; a avaliação indica quando é inferido.

## Arquitetura

```
WiFiAuditor/
├── core/analysis/   # Kotlin puro (sem Android): parser de segurança, entropia, auditoria, simulações, relatórios
└── app/             # Android: data (wifi, network, repository), feature/*, ui (tema, componentes), navigation, permissions
```

`AuditRepository` é a fonte única de verdade em memória; cada feature tem seu `ViewModel`.

## Compilar

Requisitos: JDK 17+ e Android SDK (plataforma 36). Crie `local.properties` com `sdk.dir=...` ou defina `ANDROID_HOME`.

```bash
cd WiFiAuditor
./gradlew test             # testes unitários (core + app)
./gradlew assembleDebug    # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease  # APK de release (R8); assinado se existir keystore.properties
```

Testes: `core/analysis` (parser de segurança com vetores reais, entropia, PMK com o vetor de teste do IEEE 802.11i, PIN WPS,
AP gêmeo, motor de auditoria, relatório) e `app` (lógica das telas e gerador de senhas). Em `app/src/testDebug`, um teste
Robolectric renderiza as telas principais com dados de demonstração e salva capturas em `app/build/screenshots/`.

Para assinar o release, crie `WiFiAuditor/keystore.properties` (ignorado pelo git):

```properties
storeFile=/caminho/para/minha-chave.jks
storePassword=...
keyAlias=...
keyPassword=...
```

O workflow `.github/workflows/android-wifiauditor.yml` roda os testes e publica o APK de debug como artefato a cada push.
