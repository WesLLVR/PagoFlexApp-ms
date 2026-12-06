# PagoFlex · Microservicios

Backend de PagoFlex, la app que reúne en un solo lugar los pagos mensuales de una persona (arriendo, colegio,
créditos, clubes, seguros) y le avisa antes de que venzan. Las empresas registran los cobros y el equipo de
soporte atiende los reclamos.

Todos los datos viven en estos microservicios con MySQL, así que lo que hace una persona en un teléfono lo ven
todos los demás al instante. La app Android está en https://github.com/WesLLVR/PagoFlexApp

## Qué hay en el repositorio

```
eureka-server         8761   registro de los microservicios
api-gateway           8080   puerta de entrada única para la app
usuarios-service      8081   cuentas y roles, login, recuperar clave por correo, perfil y foto
compromisos-service   8082   empresas y compromisos de pago (cuotas)
pagos-service         8083   pagos, comprobantes, historial y cumplimiento
reportes-service      8084   reportes de problema y su seguimiento
scripts/                     crear y borrar las bases de datos
```

Cada microservicio tiene su propia base de datos y no lee las tablas de otro. Cuando necesita un dato ajeno
se lo pide al otro servicio por HTTP con **WebClient**, usando el nombre con que quedó registrado en Eureka:

| Servicio | Base de datos | Le pregunta a |
|---|---|---|
| usuarios-service | `pagoflex_usuarios` | — |
| compromisos-service | `pagoflex_compromisos` | usuarios (buscar o crear a la persona por RUT) |
| pagos-service | `pagoflex_pagos` | compromisos (validar la cuota y marcarla pagada) |
| reportes-service | `pagoflex_reportes` | compromisos (dejarlo en revisión) y usuarios (validar al agente) |

La app solo conoce al gateway (`http://<ip>:8080/`), y el gateway reparte cada ruta a su servicio:

| Ruta | Servicio |
|---|---|
| `/api/usuarios/**` | usuarios-service |
| `/api/empresas/**`, `/api/compromisos/**` | compromisos-service |
| `/api/pagos/**` | pagos-service |
| `/api/reportes/**` | reportes-service |

## Cómo levantar todo

Se necesita JDK 21, IntelliJ IDEA y MySQL en el puerto 3306 con usuario `root` sin contraseña (Laragon o XAMPP).
Las bases de datos se crean solas la primera vez.

1. Iniciar MySQL en Laragon.
2. Abrir y ejecutar `eureka-server` y esperar a que diga *Started*. En `http://localhost:8761` se ve el panel.
3. Ejecutar `usuarios-service`, `compromisos-service`, `pagos-service` y `reportes-service` (en ese orden o en cualquiera).
4. Ejecutar `api-gateway` al final.
5. En el panel de Eureka deben aparecer los cinco servicios. Recién ahí abrir la app.

Si ya se habían levantado versiones anteriores, hay que **borrar las cuatro bases `pagoflex_*`** (con
`scripts/borrar_bases.sql`) antes de levantar esta versión, para que se carguen las cuotas, el administrador y las
contraseñas cifradas.

Si al llamar a un servicio aparece *503* justo después de levantarlo, hay que esperar unos segundos a que
Eureka lo registre.

## Bases de datos y datos de prueba

Cada microservicio crea su base al conectarse (`createDatabaseIfNotExist=true`) y sus tablas con
`spring.jpa.hibernate.ddl-auto=update`. Si se prefiere crearlas a mano, en la carpeta `scripts/` están:

- `crear_bases.sql`: crea las cuatro bases `pagoflex_*`.
- `borrar_bases.sql`: borra las cuatro bases para empezar de cero.

Se ejecutan desde phpMyAdmin (pestaña SQL) o desde la consola con `mysql -u root < scripts/crear_bases.sql`.

La carga de datos la hace la clase `DatosIniciales` de cada microservicio la primera vez que arranca: 8 empresas
clientes, cuentas de prueba de cada rol, compromisos en cuotas, pagos y reportes de ejemplo. Si se quiere empezar
de cero hay que ejecutar `borrar_bases.sql` y volver a levantar los servicios (los datos de prueba dependen unos de
otros, por eso conviene borrar las cuatro bases juntas).

## Envío de correos

usuarios-service envía por correo la contraseña temporal de las cuentas nuevas y el código para recuperar la
contraseña. Usa Gmail con una **contraseña de aplicación** (no la contraseña normal de la cuenta):

1. En la cuenta de Gmail que enviará los correos, activar la verificación en dos pasos.
2. Entrar a https://myaccount.google.com/apppasswords, crear una contraseña de aplicación llamada `PagoFlex` y
   copiar las 16 letras que entrega.
3. Darle esos datos a usuarios-service con variables de entorno:

| Variable | Valor |
|---|---|
| `MAIL_USERNAME` | la cuenta de Gmail, por ejemplo `pagoflex.app@gmail.com` |
| `MAIL_PASSWORD` | la contraseña de aplicación de 16 letras, sin espacios |

En IntelliJ: *Run → Edit Configurations → UsuariosServiceApplication → Environment variables* y escribir
`MAIL_USERNAME=...;MAIL_PASSWORD=...`.

Si no se configuran, el servicio funciona igual pero no envía el correo: lo escribe completo en la consola de
usuarios-service (con la contraseña temporal o el código), así se puede probar sin internet. `MAIL_HOST` y
`MAIL_PORT` permiten usar otro servidor SMTP (por defecto `smtp.gmail.com` y `587`).

## Seguridad

- Las contraseñas se guardan cifradas con **BCrypt**, nunca en texto plano.
- Toda contraseña nueva debe cumplir 6 reglas: entre 8 y 64 caracteres, una mayúscula, una minúscula, un número,
  un carácter especial y sin espacios. Además no puede ser igual a la anterior.
- Después de 5 intentos fallidos la cuenta se bloquea 15 minutos (responde *423*). Cada error avisa cuántos
  intentos quedan.
- Recuperar contraseña envía un código de 6 números **al correo**, que vence en 15 minutos, sirve una sola vez y
  se anula después de 5 intentos incorrectos. La respuesta es la misma aunque el correo no exista, para no revelar
  qué correos están registrados.
- Las cuentas nuevas (creadas por el administrador o por un ejecutivo al registrar una deuda) reciben una
  contraseña temporal aleatoria de 12 caracteres por correo y deben cambiarla al entrar por primera vez.
- El administrador puede desactivar cuentas (no pueden entrar, responde *403*) y reenviar una contraseña temporal.
- Los registros validan el RUT con su dígito verificador, el formato del correo, el teléfono de 9 dígitos y que el
  nombre tenga solo letras.

## Documentación con Swagger

Cada microservicio publica su documentación OpenAPI y se puede probar desde el navegador:

| Servicio | Swagger UI |
|---|---|
| usuarios-service | http://localhost:8081/swagger-ui.html |
| compromisos-service | http://localhost:8082/swagger-ui.html |
| pagos-service | http://localhost:8083/swagger-ui.html |
| reportes-service | http://localhost:8084/swagger-ui.html |

## Cuentas de prueba

Todas usan la contraseña `PagoFlex#2026`.

| Perfil | Correo | Qué puede hacer |
|---|---|---|
| Administrador | `admin@pagoflex.cl` | Registra clientes y trabajadores, los activa o desactiva y reenvía contraseñas |
| Usuario final | `camila@pagoflex.cl` | Tiene cuotas al día, una vencida y historial de 9 meses |
| Usuario final | `luis@pagoflex.cl` | Cuota pie de un departamento (36 cuotas), con una en revisión |
| Agente de soporte | `andres@pagoflex.cl`, `daniela@pagoflex.cl` | Toma y resuelve reportes |
| Ejecutivo | `paula@pagoflex.cl` (Altos del Maipo), `claudia@pagoflex.cl` (Crédito Andino) | Registra deudas en cuotas, las anula y elimina |

Hay más personas: `rosa`, `matias`, `fernanda`, `hector`, `javiera` y `benjamin` (usuarios finales), `ricardo`,
`valentina` y `tomas` (agentes) y `marco`, `felipe`, `gloria`, `sebastian` y `monica` (ejecutivos), todos `@pagoflex.cl`.

Cuando un ejecutivo registra una deuda para un RUT que no existe, se crea la persona y le llega al correo una
contraseña temporal que debe cambiar al entrar.

## Deudas en cuotas

Al registrar una deuda el ejecutivo indica si el monto es el **total** o el de **cada cuota** (`tipoMonto`
`TOTAL` o `POR_CUOTA`) y la cantidad de cuotas (1 a 60). Se crea un compromiso por cuota, con vencimientos
mensuales desde la fecha indicada:

- `TOTAL`: 1.200.000 en 12 cuotas son 12 cuotas de 100.000. Si no es exacto, la última cuota ajusta la diferencia
  (100.000 en 3 son 33.333, 33.333 y 33.334).
- `POR_CUOTA`: 50.000 en 3 cuotas son 3 cuotas de 50.000.
- Con 1 cuota es un pago único.
- En ambos casos cada cuota debe ser de al menos $1.000 y la deuda completa no puede superar $50.000.000.
- Si el primer vencimiento cae a fin de mes, las cuotas siguientes vencen el último día de cada mes (31 de enero,
  28 de febrero, 31 de marzo...).

El deudor ve cada cuota con su monto y paga una a la vez, en orden. Al pagar, la respuesta trae la siguiente cuota.
Una cuota anulada por la empresa no bloquea las siguientes. Mientras una cuota tiene un reporte en revisión no se
puede pagar; cuando el agente lo resuelve vuelve a quedar disponible, y si el usuario reabre el reporte se bloquea
otra vez.

## Fotos

Las fotos (perfil y comprobante del reporte) se guardan como archivo en la carpeta `uploads/` de cada
microservicio. En MySQL solo queda el nombre del archivo y la respuesta entrega la URL para mostrarla.

Se aceptan imágenes JPG, PNG o WEBP de hasta 5 MB. El servicio revisa el contenido del archivo, no solo su
nombre o tipo, así que un archivo de otro tipo renombrado como `.jpg` se rechaza. Los adjuntos del chat aceptan
además PDF, hasta 3 archivos de 5 MB por mensaje. La app reduce las fotos a 800 píxeles por lado antes de
enviarlas.

## Endpoints

Todas las rutas se pueden probar a través del gateway en `http://localhost:8080`.
Los errores responden con `{"message": "..."}` y la app muestra ese texto.

### usuarios-service

| Método | Ruta | Para qué |
|---|---|---|
| GET | `/api/usuarios?buscar=&rol=&pagina=&tamano=` | Lista paginada (filtro por rol) |
| GET | `/api/usuarios/{id}` | Un usuario · 404 |
| GET | `/api/usuarios/rut/{rut}` | Buscar por RUT · 404 |
| POST | `/api/usuarios` | Crear persona con contraseña temporal por correo (lo usa compromisos-service) · 201 · 409 si el RUT o correo existe |
| POST | `/api/usuarios/registro` | Administrador registra cliente, agente o ejecutivo: `{"adminId","nombre","rut","correo","telefono","rol","empresaId","cargo"}` · 201 · 403 si no es administrador |
| PATCH | `/api/usuarios/{id}/estado` | `{"adminId","activo"}` · activar o desactivar una cuenta |
| POST | `/api/usuarios/{id}/clave-temporal` | `{"adminId"}` · genera y envía una nueva contraseña temporal |
| POST | `/api/usuarios/login` | `{"correo","contrasena"}` · 401 si no coincide · 423 si está bloqueada · 403 si está desactivada |
| POST | `/api/usuarios/recuperar` | `{"correo"}` · envía el código al correo y responde el correo oculto (`c*****@pagoflex.cl`) |
| POST | `/api/usuarios/restablecer` | `{"correo","codigo","nueva"}` · 204 · 400 si el código no sirve |
| PUT | `/api/usuarios/{id}` | Actualizar perfil |
| PUT | `/api/usuarios/{id}/contrasena` | `{"actual","nueva"}` · 204 · 401 si la actual es incorrecta |
| POST | `/api/usuarios/{id}/avatar` | Subir foto (multipart, campo `archivo`) |
| GET | `/api/usuarios/{id}/avatar` | Ver la foto |
| DELETE | `/api/usuarios/{id}/avatar` | Quitar la foto |
| DELETE | `/api/usuarios/{id}` | Eliminar usuario · 204 |

### compromisos-service

| Método | Ruta | Para qué |
|---|---|---|
| GET | `/api/empresas`, `/api/empresas/{id}` | Empresas cliente |
| GET | `/api/compromisos?usuarioId=&empresaId=&estado=&buscar=&mes=&pagina=&tamano=` | Lista paginada. `estado` puede ser `VIGENTE`, `PENDIENTE`, `VENCIDO`, `EN_REVISION`, `PAGADO` o `ANULADO` |
| GET | `/api/compromisos/{id}` | Un compromiso (con recargo si está vencido) |
| GET | `/api/compromisos/{id}/cuotas` | Todas las cuotas de la misma deuda |
| GET | `/api/compromisos/{id}/pagable` | Si se puede pagar o qué cuota hay que pagar antes |
| GET | `/api/compromisos/resumen-mes?usuarioId=` | Total del mes, próximo vencimiento y vencidos |
| GET | `/api/compromisos/proximos?usuarioId=&dias=` | Pendientes por vencer y vencidos (para los avisos) |
| GET | `/api/compromisos/considerados?usuarioId=` | Compromisos de los últimos 12 meses (para el cumplimiento) |
| GET | `/api/compromisos/resumen-cobranza?empresaId=&mes=` | Resumen del mes para la empresa |
| POST | `/api/compromisos` | Registrar deuda: `{"empresaId","ejecutivoId","rut","nombre","correo","telefono","concepto","tipoMonto","totalCuotas","monto","vencimiento"}` · 201 con la lista de cuotas · 400 · 409 |
| PATCH | `/api/compromisos/{id}/estado` | Cambiar estado (lo usan pagos y reportes) · 409 si el cambio no corresponde |
| PATCH | `/api/compromisos/{id}/anular` | `{"motivo","comentario","ejecutivoId"}` |
| DELETE | `/api/compromisos/{id}` | Eliminar (solo pendientes) · 204 |

### pagos-service

| Método | Ruta | Para qué |
|---|---|---|
| POST | `/api/pagos` | `{"compromisoId","medioPago"}` · 201 con el pago y la siguiente cuota · 409 si ya está pagado o hay una cuota anterior |
| GET | `/api/pagos?usuarioId=&empresa=&desde=&hasta=&buscar=&pagina=&tamano=` | Historial paginado |
| GET | `/api/pagos/empresas?usuarioId=` | Empresas con pagos (para el filtro) |
| GET | `/api/pagos/cumplimiento?usuarioId=` | Porcentaje de pagos a tiempo |
| GET | `/api/pagos/compromiso/{id}` | Comprobante de un compromiso · 404 |
| GET | `/api/pagos/{id}` | Un pago |

### reportes-service

| Método | Ruta | Para qué |
|---|---|---|
| POST | `/api/reportes` | Crear reporte · deja el compromiso *En revisión* |
| GET | `/api/reportes?estado=&usuarioId=&agenteId=&buscar=&soloAtrasados=&pagina=&tamano=` | Lista paginada (los atrasados primero) |
| GET | `/api/reportes/resumen` | Contadores por estado |
| GET | `/api/reportes/{id}` | Un reporte con su historial |
| GET | `/api/reportes/compromiso/{id}` | Último reporte de un compromiso · 404 |
| PATCH | `/api/reportes/{id}/tomar` | `{"agenteId"}` · Abierto → En gestión |
| PATCH | `/api/reportes/{id}/resolver` | `{"agenteId","respuesta"}` · En gestión o Esperando respuesta → Resuelto |
| PATCH | `/api/reportes/{id}/reabrir` | `{"usuarioId","comentario"}` · Resuelto → En gestión |
| PATCH | `/api/reportes/{id}/cerrar` | `{"usuarioId"}` · Resuelto → Cerrado y el compromiso vuelve a pendiente |
| POST | `/api/reportes/{id}/foto` | Subir foto del comprobante (multipart, campo `archivo`) |
| GET | `/api/reportes/{id}/foto` | Ver la foto |
| DELETE | `/api/reportes/{id}/foto` | Quitar la foto |
| GET | `/api/reportes/{id}/mensajes` | Conversación del reporte con sus adjuntos |
| POST | `/api/reportes/{id}/mensajes` | Enviar mensaje (multipart: `autorId`, `texto` y hasta 3 `archivos` JPG, PNG, WEBP o PDF de 5 MB) · soporte → Esperando respuesta, usuario → En gestión |
| GET | `/api/reportes/{id}/adjuntos/{adjuntoId}` | Ver o descargar un adjunto |
| GET | `/api/reportes/respuestas?usuarioId=&despuesDe=` | Respuestas de soporte posteriores a un mensaje, para las notificaciones |

## Pruebas unitarias y cobertura

Cada servicio tiene pruebas de su `Service` (en usuarios-service también de las reglas de contraseña, el RUT y el envío de correos) y de sus clientes WebClient (con Mockito), de su `Controller` (con MockMvc),
del almacenamiento de fotos, de los datos iniciales y de las utilidades.

| Servicio | Pruebas | Cobertura de líneas |
|---|---|---|
| usuarios-service | 66 | 97% |
| compromisos-service | 47 | 96% |
| pagos-service | 26 | 99% |
| reportes-service | 69 | 98% |

La cobertura se mide con JaCoCo. En cada servicio:

```
mvn verify
```

Ejecuta las pruebas, genera el informe en `target/site/jacoco/index.html` y falla si la cobertura de líneas baja
del 80%. En IntelliJ también se puede usar clic derecho en `src/test/java` → *Run 'All Tests' with Coverage*.

## Notas

- En Spring Boot 4 la propiedad para que el error incluya el mensaje es `spring.web.error.include-message=always`
  (la antigua `server.error.include-message` ya no funciona).
- El gateway tiene `trusted-proxies: ".*"` para que las URL de las fotos se armen con la dirección del gateway y no
  con el puerto interno del servicio.
