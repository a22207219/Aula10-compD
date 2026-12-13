package pt.ulusofona.cd.product;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.NettyServerBuilder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import pt.ulusofona.cd.product.grpc.ProductQueryGrpcService;
import pt.ulusofona.cd.product.service.ProductService;
import pt.ulusofona.cd.product.v1.*;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductQueryGrpcIntegrationTest {

    private Server server;
    private ManagedChannel channel;
    private ProductService productService;
    private ProductQueryServiceGrpc.ProductQueryServiceBlockingStub stub;

    private final UUID supplierId = UUID.randomUUID();

    @BeforeEach
    void setup() throws Exception {

        productService = mock(ProductService.class);

        server = NettyServerBuilder.forPort(0)
                .addService(new ProductQueryGrpcService(productService))
                .build()
                .start();

        channel = NettyChannelBuilder
                .forAddress("localhost", server.getPort())
                .usePlaintext()
                .build();

        stub = ProductQueryServiceGrpc.newBlockingStub(channel);
    }

    @Test
    void countActiveProducts() {

        when(productService.count(supplierId, false))
                .thenReturn(3L);

        var request = CountProductsBySupplierRequest.newBuilder()
                .setSupplierId(supplierId.toString())
                .setDiscontinued(false)
                .build();

        var response = stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                .countProductsBySupplier(request);

        assertEquals(3L, response.getCount());
        verify(productService).count(supplierId, false);
    }

    @Test
    void countDiscontinuedProducts() {

        when(productService.count(supplierId, true))
                .thenReturn(2L);

        var request = CountProductsBySupplierRequest.newBuilder()
                .setSupplierId(supplierId.toString())
                .setDiscontinued(true)
                .build();

        var response = stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                .countProductsBySupplier(request);

        assertEquals(2L, response.getCount());
        verify(productService).count(supplierId, true);
    }

    @Test
    void countWithoutProducts() {

        when(productService.count(supplierId, false))
                .thenReturn(0L);

        var request = CountProductsBySupplierRequest.newBuilder()
                .setSupplierId(supplierId.toString())
                .setDiscontinued(false)
                .build();

        var response = stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                .countProductsBySupplier(request);

        assertEquals(0L, response.getCount());
    }

    @Test
    void invalidSupplierId() {

        var request = CountProductsBySupplierRequest.newBuilder()
                .setSupplierId("invalid-id")
                .setDiscontinued(false)
                .build();

        var exception = assertThrows(
                StatusRuntimeException.class,
                () -> stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                        .countProductsBySupplier(request));

        assertEquals(
                Status.Code.INVALID_ARGUMENT,
                exception.getStatus().getCode());
    }

    @AfterEach
    void cleanup() {

        if (channel != null) {
            channel.shutdownNow();
        }

        if (server != null) {
            server.shutdownNow();
        }
    }
}