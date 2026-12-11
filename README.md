# Detetor de Drones — Casa

Sistema **passivo** para detetar e identificar drones por cima de casa e juntar prova para queixa (PSP/GNR/ANAC). Só escuta: nunca transmite para os drones nem interfere com eles. Sem Wi-Fi de casa nem Home Assistant: o ESP32-S3 fala diretamente com a app do telemóvel por Bluetooth.

Foco: **drones comerciais**. FPV e caseiros ficam para depois.

```
 antena 2,4 ──── ESP32-S3 ─────────── Bluetooth ──► app Android
 nRF24L01+ PA/LNA ──┤  (Remote ID + histórico          (alertas, histórico,
 RX5808 (5,8 GHz) ──┘   em LittleFS)                     mapa, relatório PDF)
```

| Pasta | O quê |
|---|---|
| `firmware/` | ESP32-S3: Remote ID (Wi-Fi beacon + NAN, Bluetooth 4 e 5 Long Range), pista de drones por Wi-Fi (TELLO-, DJI, Parrot…), varrimento low-cost de 2,4 e 5,8 GHz. Guarda o histórico e serve a app por Bluetooth (Nordic UART). |
| `app-android/` | App: liga-se sozinha ao detetor, alertas com o ecrã desligado, histórico, mapa do drone e do piloto, relatório PDF. |
| `.github/workflows/` | Valida os pull requests. Em `main`, publica o APK com assinatura fixa e o firmware `.bin` na release **ultima** após passarem as compilações e os testes. |
| `pi/` | ⚠️ Obsoleto (versão antiga com Raspberry Pi). Fica só como referência. |

## Descarregar (sem compilar nada)
[Releases → ultima](../../releases/tag/ultima):
- `DetetorDrones.apk` → instalar no telemóvel (Android 12+). Assinado sempre com a mesma chave, por isso atualiza por cima.
- `detetor-s3-completo.bin` → gravar no ESP32-S3 no endereço `0x0`.

## Gravar o ESP32-S3
Num PC com Chrome: https://web.esphome.io → *Connect* → escolher a porta → *Install* (⬆) → `detetor-s3-completo.bin`. Se não ligar: carregar em BOOT, carregar em RST, largar BOOT e voltar a tentar. Para ver os registos, usar *Logs* no mesmo site.

## Ligações dos rádios low-cost
| Módulo | Pino → GPIO do S3 |
|---|---|
| nRF24L01+ PA/LNA (com adaptador 5 V) | VCC→5V, GND, CE→9, CSN→10, MOSI→11, SCK→12, MISO→13, IRQ não ligado |
| RX5808 (com o mod SPI) | +5V, GND, CH1→4, CH2→5, CH3→6, RSSI→7 |

Montar sempre as antenas antes de ligar a alimentação. Ao arrancar, os registos mostram `{"t":"rf_lowcost","nrf24":true,"rx5808":true}` se os dois módulos foram detetados. Sem eles, o firmware funciona igual, só sem varrimento.

## Protocolo Bluetooth (NUS)
Linhas JSON terminadas em `\n`.
- App → S3: `{"cmd":"time","epoch":…}`, `{"cmd":"hist","since":N,"limit":300}`, `{"cmd":"status"}`
- S3 → App: `alert`, `track`, `hist`, `hist_end`, `status`

## Estado do projeto

- **Firmware 3.8 e app Android 1.4.** A app recebe alertas, sincroniza a hora e recupera o histórico por Bluetooth. O teste inicial com o hotspot `TELLO-TESTE` confirmou um alerta Wi-Fi no telemóvel.
- **Remote ID.** O CI testa o parser com tramas sintéticas de Wi-Fi beacon, Wi-Fi NAN, BLE 4 e BLE 5 e confirma que uma trama inválida é rejeitada.
- **Indícios de Wi-Fi e rádio.** O firmware inclui um alerta experimental de provável drone DJI por rádio. A app permite marcar alertas Wi-Fi como «Não é drone» e guarda essa escolha no telemóvel e no detetor.
- **Relatório PDF.** Distingue os indícios de rádio e Wi-Fi dos registos de Remote ID. Se houver mais de 5.000 alertas no histórico, o PDF indica que a exportação é parcial.

## Validação em equipamento real

Falta registar os resultados destes ensaios com as versões acima.

- [ ] Confirmar o percurso completo com um drone que emita Remote ID, da receção no ESP32-S3 ao alerta, histórico e PDF na app.
- [ ] Validar a ligação Bluetooth no exterior com o detetor montado na caixa, incluindo alertas com o ecrã bloqueado e recuperação do histórico após perda de ligação.
- [ ] Verificar o arranque com os módulos de rádio opcionais e registar falsos positivos em condições normais de utilização.

## Limites
- Drones C0 (<250 g) e caseiros podem não emitir Remote ID. Para esses fica só o rádio, que deteta atividade mas não identifica o drone nem o piloto.
- DJI O4 (Mini 5 Pro, etc.): DroneID cifrado. Com componentes baratos dá para detetar atividade provável, mas não para ler a posição.
- Drones do Estado (polícia, militares) estão isentos de Remote ID.
