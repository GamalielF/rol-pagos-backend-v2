package ec.fin.coopsanjose.rol_pagos_backend_final.notificacion.correo;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * El texto del aviso y las variables de su plantilla. Nombra al titular para que el correo sea personal, pero no lleva
 * ningún dato del rol de pago (montos, cédula): para verlo hay que entrar al sistema.
 */
public final class PlantillaAviso {

    private static final Locale ES = Locale.forLanguageTag("es-EC");
    private static final DateTimeFormatter FECHA_LARGA = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", ES);
    private static final String SIN_NOMBRE = "Colaborador/a";
    /** Partes de apellidos compuestos ("DE LA TORRE"): van pegadas a la palabra que sigue. */
    private static final Set<String> PARTICULAS = Set.of("DE", "DEL", "LA", "LAS", "LOS", "SAN", "SANTA", "Y", "DA", "DI", "VAN", "VON");

    /**
     * El dueño del rol según el AD. Cualquier campo puede venir vacío (por ejemplo, si aún no está en el directorio).
     *
     * @param nombreCompleto como lo guarda el AD: apellidos primero y en mayúsculas ("SEPA MORA FABIO GAMALIEL")
     * @param usuario        su cuenta para ingresar al sistema ("fsepa")
     */
    public record Titular(String nombreCompleto, String cargo, String usuario) {
        public static final Titular DESCONOCIDO = new Titular(null, null, null);
    }

    private PlantillaAviso() {
    }
    /** Sin datos del titular: el saludo queda genérico. */
    public static Map<String, String> variables(YearMonth periodo, String urlSistema, String emailDestino,
                                                long numeroAviso, LocalDate hoy) {
        return variables(periodo, urlSistema, emailDestino, numeroAviso, hoy, Titular.DESCONOCIDO);
    }

    /**
     * Datos del aviso para la plantilla de la API. Incluye los nombres de la plantilla por defecto (FirstName, UserName,
     * CompanyName, NotificationDate, generado) y los propios: Mes, UrlSistema, NombreCompleto, Cargo, Usuario y
     * FechaPublicacion. Ningún valor es nulo: lo que falta queda vacío.
     */
    public static Map<String, String> variables(YearMonth periodo, String urlSistema, String emailDestino,
                                                long numeroAviso, LocalDate hoy, Titular titular) {
        Titular t = titular == null ? Titular.DESCONOCIDO : titular;
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("FirstName", primerNombre(t.nombreCompleto()));
        variables.put("UserName", emailDestino == null ? "" : emailDestino);
        variables.put("CompanyName", "COOPSANJOSE LTDA");
        variables.put("NotificationDate", hoy.toString());
        variables.put("generado", String.valueOf(numeroAviso));
        variables.put("Mes", mes(periodo));
        variables.put("UrlSistema", urlSistema == null ? "" : urlSistema.trim());
        variables.put("NombreCompleto", nombreLegible(t.nombreCompleto()));
        variables.put("Cargo", enOracion(t.cargo()));
        variables.put("Usuario", t.usuario() == null ? "" : t.usuario().trim().toLowerCase(Locale.ROOT));
        variables.put("FechaPublicacion", hoy.format(FECHA_LARGA));
        return variables;
    }

    /** "SEPA MORA FABIO GAMALIEL" -> "Fabio". Sin nombre, "Colaborador/a". */
    static String primerNombre(String nombreAd) {
        List<String> grupos = grupos(nombreAd);
        if (grupos.isEmpty()) {
            return SIN_NOMBRE;
        }
        // El AD guarda dos apellidos y luego los nombres; con menos palabras, el nombre es la última
        String nombre = grupos.size() >= 3 ? grupos.get(2) : grupos.get(grupos.size() - 1);
        return enOracion(nombre);
    }

    /**
     * "SEPA MORA FABIO GAMALIEL" -> "Fabio Gamaliel Sepa Mora". Con cuatro o más partes se ponen los nombres primero;
     * con menos no se puede saber qué es nombre y qué es apellido, y se deja en el orden del AD.
     */
    static String nombreLegible(String nombreAd) {
        List<String> grupos = grupos(nombreAd);
        if (grupos.isEmpty()) {
            return "";
        }
        List<String> orden = new ArrayList<>();
        if (grupos.size() >= 4) {
            orden.addAll(grupos.subList(2, grupos.size()));
            orden.addAll(grupos.subList(0, 2));
        } else {
            orden.addAll(grupos);
        }
        return enOracion(String.join(" ", orden));
    }

    /** Las palabras del nombre, con las partículas pegadas a la siguiente: "DE LA TORRE PEREZ JUAN" -> [DE LA TORRE, PEREZ, JUAN]. */
    private static List<String> grupos(String nombreAd) {
        List<String> grupos = new ArrayList<>();
        if (nombreAd == null || nombreAd.isBlank()) {
            return grupos;
        }
        StringBuilder pendiente = new StringBuilder();
        for (String palabra : nombreAd.trim().split("\\s+")) {
            pendiente.append(pendiente.isEmpty() ? "" : " ").append(palabra);
            if (!PARTICULAS.contains(palabra.toUpperCase(ES))) {
                grupos.add(pendiente.toString());
                pendiente.setLength(0);
            }
        }
        if (!pendiente.isEmpty()) {
            grupos.add(pendiente.toString());
        }
        return grupos;
    }

    /** "ANALISTA DE TECNOLOGIA" -> "Analista de Tecnologia": mayúscula inicial, partículas en minúscula. */
    static String enOracion(String texto) {
        if (texto == null || texto.isBlank()) {
            return "";
        }
        StringBuilder resultado = new StringBuilder();
        for (String palabra : texto.trim().toLowerCase(ES).split("\\s+")) {
            boolean particula = PARTICULAS.contains(palabra.toUpperCase(ES)) && !resultado.isEmpty();
            resultado.append(resultado.isEmpty() ? "" : " ")
                    .append(particula ? palabra : palabra.substring(0, 1).toUpperCase(ES) + palabra.substring(1));
        }
        return resultado.toString();
    }

    public static String asunto(YearMonth periodo) {
        return "Su rol de pago de " + mes(periodo) + " ya se puede consultar";
    }

    public static String cuerpo(YearMonth periodo, String urlSistema) {
        StringBuilder texto = new StringBuilder();
        texto.append("Estimado/a colaborador/a:\n\n");
        texto.append("Su rol de pago correspondiente a ").append(mes(periodo)).append(" ya está disponible.\n\n");
        if (urlSistema != null && !urlSistema.isBlank()) {
            texto.append("Para consultarlo, ingrese al sistema de Roles de Pago:\n").append(urlSistema.trim()).append("\n\n");
        }
        texto.append("Por su seguridad, este mensaje no contiene información de su rol de pago, ")
                .append("y nunca le solicitaremos su clave por correo.\n");
        texto.append("Es un mensaje automático: por favor no responda a esta dirección. ")
                .append("Si tiene dudas, comuníquese con Recursos Humanos.\n\n");
        texto.append("COOPSANJOSE LTDA\n");
        return texto.toString();
    }

    static String mes(YearMonth periodo) {
        return periodo.getMonth().getDisplayName(TextStyle.FULL, ES) + " de " + periodo.getYear();
    }
}
