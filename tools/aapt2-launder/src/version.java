public final class version {
    private version() {
    }

    public static void main(String[] args) {
        System.exit(Shim.dispatch("version", args));
    }
}
