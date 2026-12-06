package cl.duocuc.usuarios.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

@Service
public class AlmacenamientoService {

    private static final long TAMANO_MAXIMO = 5L * 1024 * 1024;
    private static final Map<String, String> EXTENSIONES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );

    private final Path carpeta;

    public AlmacenamientoService(@Value("${app.avatares.carpeta}") String carpeta) {
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.carpeta);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la carpeta de avatares: " + this.carpeta, e);
        }
    }

    public String guardar(MultipartFile archivo) {
        if (archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se recibió ninguna imagen");
        }
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen puede pesar hasta 5 MB");
        }
        byte[] contenido;
        try {
            contenido = archivo.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer la imagen");
        }
        String tipo = tipoDeImagen(contenido);
        if (tipo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen debe ser JPG, PNG o WEBP");
        }
        String nombre = UUID.randomUUID() + EXTENSIONES.get(tipo);
        try {
            Files.write(carpeta.resolve(nombre), contenido);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la imagen");
        }
        return nombre;
    }

    public static String tipoDeImagen(byte[] datos) {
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
        if (datos == null || datos.length < desde + firma.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if (datos[desde + i] != firma[i]) {
                return false;
            }
        }
        return true;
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
}
