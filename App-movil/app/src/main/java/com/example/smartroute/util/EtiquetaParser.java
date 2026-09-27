package com.example.smartroute.util;

import androidx.annotation.Nullable;

import com.example.smartroute.models.DatosEtiqueta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrae los datos de una etiqueta de paquetería: primero del contenido del QR (si trae campos
 * estructurados) y, si no, del texto impreso reconocido por OCR.
 * Sin dependencias de Android para poder probarlo con JUnit.
 */
public final class EtiquetaParser {

    /** Tipos de vía habituales en España (también catalán/gallego/euskera). */
    private static final String VIAS =
            "calle|carrer|rúa|rua|karrika|avenida|avda|avd|av|passeig|paseo|pº|po|plaza|plaça|pza|praza|"
                    + "camino|camí|carretera|ctra|crta|ronda|travesía|travesia|trav|travessera|glorieta|gran vía|gran via|"
                    + "urbanización|urbanizacion|urb|polígono|poligono|pol|parque|bulevar|bulevard|vía|via|callejón|callejon|cuesta|bajada|subida";
    /** "C/", "C." y "Pl." van aparte: acaban en signo. "C." exige un número detrás para no confundir "C.P." o "C. García". */
    private static final Pattern P_VIA = Pattern.compile(
            "(?i)^\\s*(?:(?:" + VIAS + ")(?![\\p{L}\\p{N}])|c\\s?/|pl\\.|c\\.(?=\\s*\\p{L}{2,}.*\\d))[\\s.,]*(.{2,80})$");
    private static final Pattern P_PREFIJO_DIRECCION = Pattern.compile(
            "(?i)^\\s*(direcci[óo]n(?: de entrega)?|domicilio|dir\\.?)\\s*[:.-]\\s*");
    /** Código postal español: 01xxx–52xxx. */
    private static final Pattern P_CP = Pattern.compile("\\b(0[1-9]\\d{3}|[1-4]\\d{4}|5[0-2]\\d{3})\\b");
    private static final Pattern P_TEL = Pattern.compile("(?<!\\d)(?:(?:\\+|00)?34[\\s.-]?)?([6-9]\\d{2})[\\s.-]?(\\d{2})[\\s.-]?(\\d{2})[\\s.-]?(\\d{2})\\b");
    private static final Pattern P_TRACKING = Pattern.compile(
            "(?i)(?:n[ºo°.]?\\s*(?:de\\s*)?(?:env[ií]o|expedici[óo]n|pedido|bulto|paquete)|tracking|seguimiento|localizador|albar[áa]n|ref\\.?)\\s*[:# ]\\s*([A-Z0-9][A-Z0-9-]{5,30})");
    private static final Pattern P_ETIQUETA_DEST = Pattern.compile(
            "(?i)^\\s*(destinatario|entregar a|consignatario|receptor|para|cliente)\\b\\s*[:.-]?\\s*(.*)$");
    /** "D.", "Sra."… El punto es obligatorio: sin él, "DHL" o "DANIEL" pasarían por tratamiento. */
    private static final Pattern P_TRATAMIENTO = Pattern.compile("(?i)^\\s*(sra|sr|d[ñn]a|d)\\s*[.:]\\s*(?=\\p{L}{2})");
    private static final Pattern P_REMITENTE = Pattern.compile("(?i)^\\s*(remitente|remite|origen|expedidor|from|devolver a)\\b");
    /** Palabras que nunca forman parte de un nombre ni de una dirección. */
    /** clave:"valor con comas"  |  clave=valor (admite comas si no empieza otra clave detrás) */
    private static final Pattern P_CLAVE_VALOR = Pattern.compile(
            "\"?([A-Za-zÁÉÍÓÚÑáéíóúñ_ ]{2,20})\"?\\s*[:=]\\s*"
                    + "(?:\"([^\"]{1,120})\""
                    + "|([^\";&\\n}\\]]{1,120}?)"
                    + "(?=\\s*(?:[;&\\n}\\]]|$|,\\s*\"?[A-Za-zÁÉÍÓÚÑáéíóúñ_ ]{2,20}\"?\\s*[:=])))");
    private static final Pattern P_RUIDO = Pattern.compile(
            "(?i)^(direcci[óo]n|domicilio|peso|kg|bultos?|volumen|fecha|hora|servicio|entrega|reembolso|portes|iva|total|importe|"
                    + "c\\.?o\\.?d\\.?|express|estandar|est[áa]ndar|24h|48h|nacional|internacional|" + VIAS + ")\\b.*");

    /** Calle con su primer número, y lo que venga detrás. */
    private static final Pattern P_HASTA_NUMERO = Pattern.compile("^(.*?\\p{L}.*?\\d+)(?!\\d)(.*)$");
    /** Piso o puerta inequívocos ("3º A", "piso 2", "izq."). Una letra o un número sueltos pueden ser otro portal. */
    private static final Pattern P_PISO = Pattern.compile("(?<![\\p{L}\\d])(?:"
            + "\\d{1,2}\\s?[º°](?:\\s?(?:[a-z]|\\d{1,2}[ªa]?|izquierda|izqda|izq|derecha|dcha|dch))?"
            + "|(?:piso|planta|puerta|pta|escalera|esc)\\.?\\s?(?:\\d{1,3}[ºª]?|[a-z]|baja|izquierda|izqda|izq|derecha|dcha|dch)"
            + "|bajo|ático|atico|entresuelo|izquierda|izqda|izq|derecha|dcha|dch)(?![\\p{L}\\d])");

    private EtiquetaParser() {
    }

    /** ¿Las dos direcciones difieren como mucho en el piso o la puerta? En la duda, false (se vuelve a buscar). */
    public static boolean mismoPortal(@Nullable String a, @Nullable String b) {
        String portal = sinPiso(a);
        return portal != null && portal.equals(sinPiso(b));
    }

    @Nullable
    private static String sinPiso(@Nullable String direccion) {
        if (direccion == null) return null;
        Matcher m = P_HASTA_NUMERO.matcher(direccion.toLowerCase(Locale.ROOT));
        if (!m.matches()) return null;
        return (m.group(1) + P_PISO.matcher(m.group(2)).replaceAll(" ")).replaceAll("[\\s,.]+", " ").trim();
    }

    /**
     * @param textoOcr texto completo reconocido en la etiqueta (puede ser null)
     * @param codigos  contenidos de los códigos de barras/QR leídos
     */
    public static DatosEtiqueta parsear(@Nullable String textoOcr, @Nullable List<String> codigos) {
        DatosEtiqueta datos = new DatosEtiqueta();
        // 1) Los códigos: un QR puede traer los campos ya estructurados
        if (codigos != null) {
            for (String c : codigos) {
                if (c == null || c.trim().isEmpty()) continue;
                DatosEtiqueta delCodigo = deCodigo(c);
                datos.completarCon(delCodigo);
            }
        }
        // 2) El texto impreso completa lo que falte
        if (textoOcr != null && !textoOcr.trim().isEmpty()) {
            datos.completarCon(deTexto(textoOcr));
        }
        return datos;
    }

    // ------------------------------------------------------------------ códigos

    /**
     * Un QR de etiqueta puede llevar JSON, pares {@code clave=valor} o líneas {@code clave: valor}.
     * Si no se reconoce ningún campo, el contenido se guarda como número de envío.
     */
    static DatosEtiqueta deCodigo(String contenido) {
        DatosEtiqueta d = new DatosEtiqueta();
        String limpio = contenido.trim();
        boolean estructurado = false;

        // Pares clave:valor / clave=valor (JSON, ; & o saltos de línea). Los valores entre comillas
        // pueden contener comas ("C/ Rosales 8, 2ºC"), por eso no se parte el texto por separadores.
        Matcher m = P_CLAVE_VALOR.matcher(limpio);
        while (m.find()) {
            String clave = quitarTildes(m.group(1).trim().toLowerCase(Locale.ROOT));
            String valor = (m.group(2) != null ? m.group(2) : m.group(3)).trim();
            if (valor.isEmpty()) continue;
            if (clave.matches("(direccion|address|addr|calle|street|via|domicilio)")) {
                d.direccion = valor;
                estructurado = true;
            } else if (clave.matches("(cp|codigo postal|postal|postalcode|zip|zipcode)")) {
                d.zona = d.zona == null ? valor : valor + " " + d.zona;
                estructurado = true;
            } else if (clave.matches("(ciudad|city|localidad|poblacion|town|municipio)")) {
                d.zona = d.zona == null ? valor : d.zona + " " + valor;
                estructurado = true;
            } else if (clave.matches("(nombre|name|destinatario|recipient|cliente|consignee)")) {
                d.destinatario = valor;
                estructurado = true;
            } else if (clave.matches("(telefono|tel|phone|movil|mobile)")) {
                d.telefono = normalizarTelefono(valor);
                estructurado = true;
            } else if (clave.matches("(codigo|code|tracking|envio|expedicion|shipment|id|referencia|ref)")) {
                d.codigo = valor;
                estructurado = true;
            }
        }

        if (!estructurado) {
            // Texto libre con varias líneas: se trata como si fuera el texto de la etiqueta
            if (limpio.contains("\n")) {
                d.completarCon(deTexto(limpio));
            }
            if (!DatosEtiqueta.noVacio(d.codigo) && !limpio.contains("\n")) {
                d.codigo = limpio.length() > 40 ? limpio.substring(0, 40) : limpio;
            }
        }
        return d;
    }

    // ------------------------------------------------------------------ texto OCR

    static DatosEtiqueta deTexto(String texto) {
        DatosEtiqueta d = new DatosEtiqueta();
        List<String> lineas = new ArrayList<>();
        for (String l : texto.split("\\r?\\n")) {
            String t = l.trim();
            if (!t.isEmpty()) lineas.add(t);
        }

        // El bloque del remitente se ignora: sus líneas van desde "REMITENTE" hasta el destinatario
        int inicio = 0, fin = lineas.size();
        for (int i = 0; i < lineas.size(); i++) {
            if (P_REMITENTE.matcher(lineas.get(i)).find()) {
                inicio = i + 1;
            }
            Matcher md = P_ETIQUETA_DEST.matcher(lineas.get(i));
            if (md.matches()) {
                inicio = i; // a partir de aquí empiezan los datos de entrega
                break;
            }
        }
        List<String> utiles = lineas.subList(Math.min(inicio, lineas.size()), fin);

        int idxVia = -1;
        for (int i = 0; i < utiles.size(); i++) {
            String linea = P_PREFIJO_DIRECCION.matcher(utiles.get(i)).replaceFirst("");

            // Dirección: primera línea que empiece por un tipo de vía
            if (idxVia < 0 && P_VIA.matcher(linea).matches()) {
                idxVia = i;
                d.direccion = limpiarDireccion(linea);
            }
            // Código postal (+ ciudad en la misma línea)
            if (!DatosEtiqueta.noVacio(d.zona)) {
                Matcher mc = P_CP.matcher(linea);
                if (mc.find()) {
                    String cp = mc.group(1);
                    String resto = (linea.substring(0, mc.start()) + " " + linea.substring(mc.end())).trim();
                    resto = resto.replaceAll("[,;|]+", " ").replaceAll("\\s{2,}", " ").trim();
                    if (resto.length() > 30) resto = "";
                    d.zona = resto.isEmpty() ? cp : cp + " " + capitalizar(resto);
                }
            }
            // Teléfono
            if (!DatosEtiqueta.noVacio(d.telefono)) {
                Matcher mt = P_TEL.matcher(linea);
                if (mt.find()) d.telefono = normalizarTelefono(mt.group());
            }
            // Número de envío explícito
            if (!DatosEtiqueta.noVacio(d.codigo)) {
                Matcher mk = P_TRACKING.matcher(linea);
                if (mk.find()) d.codigo = mk.group(1);
            }
        }

        d.destinatario = buscarDestinatario(utiles, idxVia);
        return d;
    }

    /** Nombre del destinatario: tras la etiqueta "Destinatario:" o la línea anterior a la dirección. */
    @Nullable
    private static String buscarDestinatario(List<String> lineas, int idxVia) {
        for (String linea : lineas) {
            Matcher m = P_ETIQUETA_DEST.matcher(linea);
            if (m.matches()) {
                String resto = m.group(2).trim();
                if (esNombre(resto)) return nombre(resto);
            }
        }
        if (idxVia > 0) {
            // La línea justo encima de la calle suele ser el nombre
            for (int i = idxVia - 1; i >= 0 && i >= idxVia - 3; i--) {
                String candidata = lineas.get(i);
                if (esNombre(candidata)) return nombre(candidata);
            }
            return null;
        }
        // Sin línea de calle (p. ej. la dirección venía en el QR): primera línea con pinta de nombre
        for (String candidata : lineas) {
            if (esNombre(candidata)) return nombre(candidata);
        }
        return null;
    }

    /** "SRA. ANA RUIZ" → "Ana Ruiz". */
    private static String nombre(String s) {
        return capitalizar(P_TRATAMIENTO.matcher(s).replaceFirst(""));
    }

    /** Dos o más palabras alfabéticas, sin cifras ni palabras de logística. */
    static boolean esNombre(@Nullable String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.length() < 5 || t.length() > 60) return false;
        if (t.matches(".*\\d.*")) return false;
        if (P_RUIDO.matcher(t).matches()) return false;
        return t.matches("[\\p{L}][\\p{L}'´`.\\-\\s]{3,}") && t.trim().split("\\s+").length >= 2;
    }

    /** Normaliza la escritura de la calle. */
    private static String limpiarDireccion(String linea) {
        String t = linea.trim().replaceAll("\\s{2,}", " ").replaceAll("[,;]\\s*$", "");
        return capitalizar(t);
    }

    /** Las etiquetas vienen en mayúsculas; se pasa a "Calle Mayor 12" para que se lea bien. */
    static String capitalizar(String s) {
        String t = s.trim().replaceAll("\\s{2,}", " ");
        if (!t.equals(t.toUpperCase(Locale.ROOT))) return t; // ya tiene minúsculas: se respeta
        StringBuilder sb = new StringBuilder(t.length());
        boolean inicio = true;
        for (char c : t.toLowerCase(new Locale("es", "ES")).toCharArray()) {
            sb.append(inicio && Character.isLetter(c) ? Character.toUpperCase(c) : c);
            // 'º' y 'ª' cuentan como letra para Java, pero en "3ºA" la A sigue siendo inicio de palabra
            boolean ordinal = c == 'º' || c == 'ª' || c == '°';
            inicio = ordinal || (!Character.isLetter(c) && c != '\'');
        }
        return sb.toString();
    }

    static String normalizarTelefono(String s) {
        String d = s.replaceAll("[^0-9+]", "");
        if (d.startsWith("00")) d = "+" + d.substring(2);
        if (d.matches("34[6-9]\\d{8}")) d = "+" + d;
        if (d.length() == 9 && d.matches("[6-9].*")) d = "+34" + d;
        return d;
    }

    private static String quitarTildes(String s) {
        return s.replace('á', 'a').replace('é', 'e').replace('í', 'i').replace('ó', 'o').replace('ú', 'u').replace('ñ', 'n');
    }
}
