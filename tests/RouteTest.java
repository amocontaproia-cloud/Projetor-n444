package dev.lusecurity.hymini;

public final class RouteTest {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError();
    }

    public static void main(String[] args) {
        String peer = "192.168.1.9";
        AdbRoute route = new AdbRoute(peer);
        check(route.select(0) == 5555);
        check(route.select(5902) == 5902);
        route.service("192.168.1.20", AdbRoute.CLASSIC, 7000);
        check(route.select(0) == 5555);
        route.receiver("HY23\n6041\nAndroid");
        check(route.select(5902) == 6041);
        route.service(peer, AdbRoute.CLASSIC, 4821);
        check(route.select(5902) == 4821);
        route.service(peer, AdbRoute.PAIR, 4821);
        check(route.select(0) == 6041);
        route.service(peer, AdbRoute.SECURE, 6041);
        check(route.select(0) == 0);
        route = new AdbRoute(peer);
        route.service(peer, AdbRoute.SECURE, 33453);
        check(route.select(33453) == 0);
        route = new AdbRoute(peer);
        for (String raw : new String[]{"", "x", "-1", "65536", "39184", "2147483648"})
            check(AdbRoute.port(raw) == 0);
        route.receiver("HY23\n-1\nAndroid");
        check(route.select(0) == 5555);
        System.out.println("PASS: service types, address, priority, fallback, invalid ports");
    }
}
