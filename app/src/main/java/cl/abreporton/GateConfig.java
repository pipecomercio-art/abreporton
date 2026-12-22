package cl.abreporton;

/** Configuración de un portón. Cada widget tiene la suya. */
public final class GateConfig {
    public enum Type {
        DEMO("Demo (no abre nada)"),
        SHELLY_GEN1("Shelly Gen1, wifi local"),
        SHELLY_GEN2("Shelly Plus/Pro/Gen3, wifi local"),
        SHELLY_CLOUD("Shelly Cloud, desde cualquier lugar"),
        WEBHOOK("Webhook HTTPS propio");

        public final String label;
        Type(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public final Type type;
    public final String name;
    /** IP local, servidor de Shelly Cloud o URL del webhook. */
    public final String address;
    /** Solo Shelly Cloud. */
    public final String deviceId;
    /** Solo Shelly Gen1; Gen2 y posteriores siempre usan "admin". */
    public final String user;
    /** Contraseña, auth_key o token. */
    public final String secret;

    public GateConfig(Type type, String name, String address, String deviceId, String user, String secret) {
        this.type = type;
        this.name = name;
        this.address = address;
        this.deviceId = deviceId;
        this.user = user;
        this.secret = secret;
    }

    /** Devuelve null si es válida, o el error para mostrar. */
    public String validate() {
        switch (type) {
            case DEMO:
                return null;
            case SHELLY_GEN1:
            case SHELLY_GEN2:
                return isPrivateIp(address) ? null : "Escribe la IP local del Shelly, por ejemplo 192.168.1.50";
            case SHELLY_CLOUD:
                if (!address.matches("[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)*\\.shelly\\.cloud"))
                    return "El servidor debe terminar en .shelly.cloud";
                if (!deviceId.matches("[a-zA-Z0-9]+")) return "Falta el ID del dispositivo";
                return secret.isEmpty() ? "Falta la clave (auth_key)" : null;
            default:
                if (!address.matches("https://[^\\s/@]+(/\\S*)?")) return "La URL debe empezar con https://";
                return secret.length() < 16 ? "Usa un token de al menos 16 caracteres" : null;
        }
    }

    static boolean isPrivateIp(String s) {
        if (!s.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] p = s.split("\\.");
        int[] n = new int[4];
        for (int i = 0; i < 4; i++) {
            n[i] = Integer.parseInt(p[i]);
            if (n[i] > 255) return false;
        }
        return n[0] == 10 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] >= 16 && n[1] <= 31);
    }
}
