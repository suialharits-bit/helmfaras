package android.print;

public class PrintResultCallbackBridge {
    public static abstract class LayoutResultCallbackBridge extends PrintDocumentAdapter.LayoutResultCallback {
        public LayoutResultCallbackBridge() {
            super();
        }
    }

    public static abstract class WriteResultCallbackBridge extends PrintDocumentAdapter.WriteResultCallback {
        public WriteResultCallbackBridge() {
            super();
        }
    }
}
