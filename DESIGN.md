# DESIGN.md — ImportManager

Diseño técnico y de experiencia de la app. Complementa a `AGENTS.md`.

## Visión
App móvil offline para gestionar un negocio de importación a Cuba: registrar
compras (con costos de envío y peso/dimensiones), vender, controlar clientes y
deudas, y **compartir promociones** de productos por WhatsApp/Facebook.

Principios:
- **Offline primero**: todo vive en Room; no se depende de red.
- **Datos del usuario sagrados**: migraciones no destructivas, respaldos
  verificables (SHA-256).
- **Rápido de usar**: flujo de registro corto, promociones reutilizables.

## Arquitectura
```
MainActivity (Compose)
   └── MainViewModel (estado + casos de uso)
        └── AppDatabase (Room)  ── Purchase / Sale / Customer
                                └─ PromoVariant / PromoImage
   UI: ui/screens (pantallas) · ui/components (Layout, SharePreviewDialog, …)
   lib: ShareHelper, BackupHelper, ImageCompressor, SecurityPreferences, Crypto
```
- Sin inyección de dependencias: el ViewModel obtiene los DAOs directamente.
- Navegación por estado (`activeScreen`): `setup_pin`, `login`, `history`,
  `dashboard`, `purchase_form`, `settings`.

## Flujos de navegación
- **Inicio**: si no hay PIN → configurar PIN; si hay → login.
- **Tras autenticar** (login o creación de PIN) se entra directo a **Historial**.
- **Historial**: pestañas Compras / Ventas / Clientes. El filtro por defecto de
  Compras es **"En Cuba"** (se puede cambiar a otros estados o "Todos").

## Modelo de datos (Room, versión 4)
- `purchases`: producto comprado. Campos de costo/envío, `status`
  (`Planificado` | `En Tránsito` | `En Cuba` | `Vendido`), foto principal y
  `marketingCopy` (copy principal legado).
- `sales`: ventas por compra; FK a `purchases` con `ON DELETE CASCADE`.
- `customers`: clientes y notas.
- **`promo_variants`** (nuevo): promociones alternativas de un producto. Cada
  variante tiene `label` opcional, `copy` y orden. FK a `purchases` CASCADE.
- **`promo_images`** (nuevo): una o varias imágenes por variante (`photoBase64`).
  FK a `promo_variants` CASCADE.

### Migraciones
- `1→2`: clientes + campos de venta/seguimiento.
- `2→3`: `marketingCopy` en compras.
- `3→4`: tablas `promo_variants` y `promo_images`. El `marketingCopy` existente
  se migra como primera promoción para no perder información.
- Regla: **nunca** `fallbackToDestructiveMigration`.

## Promociones (feature principal)
Un producto puede tener:
1. Una **promoción principal**: foto principal + copy principal (`marketingCopy`).
2. **N promociones alternativas**, cada una con su propio texto y 1..n imágenes.

Al compartir se abre `SharePreviewDialog`:
- Selector de promoción (chips: "Principal", "Promo 1"…).
- Texto editable (se inicializa con el copy de la variante elegida).
- Miniaturas de las imágenes de la variante.
- Botones WhatsApp / Facebook. Si la app destino no está instalada, se usa el
  selector del sistema (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`).

Almacenamiento de imágenes: compresión a JPEG (lado máx. 800 px, < 450 KB) vía
`ImageCompressor`, guardadas como Base64 en Room. Al compartir se escriben
temporalmente en `cacheDir/share` y se exponen con `FileProvider`
(`${applicationId}.fileprovider`).

## Respaldo
`BackupHelper` serializa a JSON (`version 1.1`):
- `purchases`, `sales`, `promoVariants`, `promoImages`, `config`.
- `checksum` = SHA-256 del bloque `data`.
- La restauración es tolerante: si un respaldo antiguo no trae promociones se
  importa igual. Los IDs se remapean al insertar (compras → variantes → imágenes).
- Exportación a Descargas vía MediaStore (API 29+) o ruta pública (API < 29).

## Seguridad local
- PIN de 4 dígitos guardado como SHA-256 (nunca en claro).
- Bloqueo temporal tras 3 intentos fallidos (30 s).
- "Eliminar todos los datos": borra promociones, ventas, compras, clientes,
  caché de compartir y el PIN; deja la app como recién instalada.

## UI / tema
- Material 3, tema oscuro con acento ámbar (`ui/theme`).
- Tarjetas con borde sutil, badges de estado por color:
  `Planificado` gris, `En Tránsito` azul, `En Cuba` ámbar, `Vendido` verde.
- Layout inferior de 4 accciones: Panel · Historial · Registrar · Ajustes.

## Incrementos entregados
- **v4 (actual)**: promociones múltiples (copy + imágenes), historial como
  pantalla inicial con filtro "En Cuba", eliminación de "Cargar Datos de Prueba",
  endurecimiento de "Eliminar todos los datos".
