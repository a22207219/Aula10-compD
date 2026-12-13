package pt.ulusofona.cd.supplier.exception;

public class ProductServiceUnavailableException extends RuntimeException {
    public ProductServiceUnavailableException(String m) {
        super(m);
    }
}