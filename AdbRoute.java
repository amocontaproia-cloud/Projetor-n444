package dev.lusecurity.hymini;

/** Only use a service from the authenticated receiver's address. */
final class AdbRoute {
    static final String CLASSIC = "_adb._tcp.";
    static final String SECURE = "_adb-tls-connect._tcp.";
    static final String PAIR = "_adb-tls-pairing._tcp.";
    private final String host;
    private int advertised, configured, secure, pairing;
    private String report = "Atualize também o HY Mini do projetor para obter o diagnóstico.";

    AdbRoute(String host) { this.host = host; }

    static int port(String value) {
        try {
            int n = Integer.parseInt(value.trim());
            if (n > 0 && n <= 65535 && n != Link.PORT) return n;
        } catch (NumberFormatException ignored) { }
        return 0;
    }

    void receiver(String result) {
        String[] fields = result.split("\n", 3);
        if (fields.length == 3 && fields[0].equals("HY23")) {
            configured = port(fields[1]);
            report = fields[2];
        }
    }

    void service(String ip, String type, int number) {
        if (!host.equals(ip) || port(Integer.toString(number)) == 0) return;
        switch (type) {
            case CLASSIC: advertised = number; break;
            case SECURE: secure = number; break;
            case PAIR: pairing = number; break;
        }
    }

    private boolean classic(int value) {
        return value > 0 && value != secure && value != pairing && value != Link.PORT && value <= 65535;
    }

    int select(int saved) {
        if (classic(advertised)) return advertised;
        if (classic(configured)) return configured;
        if (classic(saved)) return saved;
        if (secure != 0 || pairing != 0) return 0;
        return 5555;
    }

    String details(int saved) {
        int selected = select(saved);
        String source = selected == 0 ? "Só encontrei depuração com pareamento próprio. Este modo exige ADB clássico."
            : selected == advertised ? "Porta " + selected + " anunciada na rede"
            : selected == configured ? "Porta " + selected + " informada pelo projetor"
            : selected == saved ? "Última porta confirmada · " + saved
            : "Nenhuma porta anunciada. Tentativa padrão · 5555";
        if (secure != 0) source += "\nConexão TLS · " + secure;
        if (pairing != 0) source += "\nPareamento TLS · " + pairing;
        return host + "\n" + source + "\n\n" + report;
    }
}
