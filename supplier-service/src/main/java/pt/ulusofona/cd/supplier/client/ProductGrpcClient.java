package pt.ulusofona.cd.supplier.client;

import org.springframework.stereotype.Component;
import org.springframework.grpc.client.GrpcChannelFactory;
import pt.ulusofona.cd.product.v1.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class ProductGrpcClient {

    private final ProductQueryServiceGrpc.ProductQueryServiceBlockingStub stub;

    public ProductGrpcClient(GrpcChannelFactory channels) {
        this.stub = ProductQueryServiceGrpc.newBlockingStub(
                channels.createChannel("product"));
    }

    public long count(UUID supplierId, boolean discontinued) {

        var request = CountProductsBySupplierRequest.newBuilder()
                .setSupplierId(supplierId.toString())
                .setDiscontinued(discontinued)
                .build();

        return stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                .countProductsBySupplier(request)
                .getCount();
    }
}