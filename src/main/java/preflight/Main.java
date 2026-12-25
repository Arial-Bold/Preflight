package preflight;

public final class Main {
    public static void main(String[] args) {
        if (args.length > 0 && !args[0].startsWith("-psn")) {        // (old Macs give an app its process number)
            java.util.List<String> a = java.util.List.of(args);
            System.setProperty("java.awt.headless", "true");
            System.exit(switch (args[0]) {
                case "--selftest" -> Selftest.run();
                case "--seal" -> Seal.run(a.subList(1, a.size()));
                default -> Cli.run(args);
            });
        }
        App.open();
    }
}
