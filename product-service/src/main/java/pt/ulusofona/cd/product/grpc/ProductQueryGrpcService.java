package pt.ulusofona.cd.product.grpc;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Service;
import pt.ulusofona.cd.product.service.ProductService;
import pt.ulusofona.cd.product.v1.*;
import java.util.UUID;

@Service
public class ProductQueryGrpcService
        extends ProductQueryServiceGrpc.ProductQueryServiceImplBase {

    private final ProductService productService;

    public ProductQueryGrpcService(ProductService productService) {
        this.productService = productService;
    }

    @Override
    public void countProductsBySupplier(
            CountProductsBySupplierRequest request,
            StreamObserver<CountProductsBySupplierResponse> responseObserver) {

        UUID supplierId;

        try {
            supplierId = UUID.fromString(request.getSupplierId());
        } catch (IllegalArgumentException e) {
            responseObserver.onError(
                    Status.INVALID_ARGUMENT
                            .withDescription("Invalid supplier ID")
                            .asRuntimeException());
            return;
        }

        long count = productService.count(
                supplierId, request.getDiscontinued());

        responseObserver.onNext(
                CountProductsBySupplierResponse.newBuilder()
                        .setCount(count)
                        .build());

        responseObserver.onCompleted();
    }
}