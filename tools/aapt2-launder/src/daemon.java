public final class daemon {
    private daemon() {
    }

    public static void main(String[] args) {
        System.exit(Shim.dispatch("daemon", args));
    }
}
