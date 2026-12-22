# WIDGET SAFECARD

> Prototipo no oficial. No está hecho, respaldado ni autorizado por Safecard, y no se conecta a sus sistemas. "Safecard" es marca de su titular.

Widget Android de un toque para abrir un portón, con huella o PIN. Requiere Android 11 o superior.

| Conexión | Para qué sirve |
|---|---|
| Demo | Mostrar la experiencia. No envía nada por la red. |
| Shelly Gen1 / Gen2+ local | Portón con un relé Shelly, en el mismo wifi. |
| Shelly Cloud | El mismo relé, desde cualquier lugar. |
| Webhook HTTPS | Cualquier sistema que acepte `POST` con `Authorization: Bearer <token>` y cuerpo `{"action":"open"}`. |

## Reglas de diseño

- Cada toque pide huella o PIN.
- Se envía una sola orden y nunca se reintenta: otro pulso podría detener o cerrar el portón.
- "Orden enviada" no significa "portón abierto": la app no tiene sensor.
- Las claves se cifran con Android Keystore y quedan fuera de los respaldos.
- `http://` solo se permite hacia IP privadas; todo lo demás va por HTTPS.
- No se conecta a Safecard. Eso requiere su API y su autorización.

## Compilar

Con Android Studio, o con el SDK 35 instalado: `gradle test assembleDebug`.
El APK queda en `app/build/outputs/apk/debug/`.
