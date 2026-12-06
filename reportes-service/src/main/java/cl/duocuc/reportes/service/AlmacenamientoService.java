package cl.duocuc.reportes.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

@Service
public class AlmacenamientoService {

    private static final long TAMANO_MAXIMO = 5L * 1024 * 1024;
    private static final Map<String, String> EXTENSIONES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp",
            "application/pdf", ".pdf"
    );

    private final Path carpeta;

    public AlmacenamientoService(@Value("${app.fotos.carpeta}") String carpeta) {
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.carpeta);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la carpeta de fotos: " + this.carpeta, e);
        }
    }

    public String guardar(MultipartFile archivo) {
        if (archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se recibió ninguna imagen");
        }
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen puede pesar hasta 5 MB");
        }
        byte[] datos = contenido(archivo);
        String tipo = detectarTipo(datos);
        if (tipo == null || !tipo.startsWith("image/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen debe ser JPG, PNG o WEBP");
        }
        String nombre = UUID.randomUUID() + EXTENSIONES.get(tipo);
        try {
            Files.write(carpeta.resolve(nombre), datos);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la imagen");
        }
        return nombre;
    }

    public static String tipoDeContenido(byte[] datos) {
        String tipo = detectarTipo(datos);
        return tipo == null ? "application/octet-stream" : tipo;
    }

    public byte[] leer(String nombre) {
        try {
            return Files.readAllBytes(carpeta.resolve(nombre));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "La imagen no existe en el servidor");
        }
    }

    public void eliminar(String nombre) {
        if (nombre == null) {
            return;
        }
        try {
            Files.deleteIfExists(carpeta.resolve(nombre));
        } catch (IOException ignorada) {
        }
    }

    public String tipoDeAdjunto(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uno de los archivos está vacío");
        }
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada archivo puede pesar hasta 5 MB");
        }
        String tipo = detectarTipo(contenido(archivo));
        if (tipo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se aceptan imágenes JPG, PNG o WEBP y documentos PDF");
        }
        return tipo;
    }

    public String guardarAdjunto(MultipartFile archivo, String tipo) {
        String nombre = UUID.randomUUID() + EXTENSIONES.get(tipo);
        try {
            Files.write(carpeta.resolve(nombre), contenido(archivo));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar el archivo");
        }
        return nombre;
    }

    private byte[] contenido(MultipartFile archivo) {
        try {
            return archivo.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer el archivo");
        }
    }

    private static String detectarTipo(byte[] datos) {
        if (empiezaCon(datos, 0, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
            return "application/pdf";
        }
        if (empiezaCon(datos, 0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return "image/jpeg";
        }
        if (empiezaCon(datos, 0, new byte[]{(byte) 0x89, 'P', 'N', 'G'})) {
            return "image/png";
        }
        if (empiezaCon(datos, 0, "RIFF".getBytes(StandardCharsets.US_ASCII))
                && empiezaCon(datos, 8, "WEBP".getBytes(StandardCharsets.US_ASCII))) {
            return "image/webp";
        }
        return null;
    }

    private static boolean empiezaCon(byte[] datos, int desde, byte[] firma) {
        return datos.length >= desde + firma.length
                && Arrays.equals(datos, desde, desde + firma.length, firma, 0, firma.length);
    }
}
