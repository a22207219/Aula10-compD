package pt.ulusofona.cd.supplier.service;

import pt.ulusofona.cd.supplier.client.ProductGrpcClient;
import io.grpc.StatusRuntimeException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.cd.supplier.exception.ResourceNotFoundException;
import pt.ulusofona.cd.supplier.mapper.SupplierMapper;
import pt.ulusofona.cd.supplier.model.Supplier;
import pt.ulusofona.cd.supplier.model.dto.*;
import pt.ulusofona.cd.supplier.repository.SupplierRepository;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.Instant;
import tools.jackson.databind.ObjectMapper;
import pt.ulusofona.cd.supplier.event.*;

@Service
public class SupplierService {

    private final SupplierRepository repo;
    private final SupplierMapper mapper;
    private final ProductGateway products;
    private final KafkaTemplate<String,String> kafka;
    private final ObjectMapper jsonMapper;
    private final ProductGrpcClient productGrpcClient;

    public SupplierService(SupplierRepository repo,
                           SupplierMapper mapper,
                           ProductGateway products,
                           KafkaTemplate<String,String> kafka,
                           ObjectMapper jsonMapper,
                           ProductGrpcClient productGrpcClient) {
        this.repo = repo;
        this.mapper = mapper;
        this.products = products;
        this.kafka = kafka;
        this.jsonMapper = jsonMapper;
        this.productGrpcClient = productGrpcClient;
    }

    @Transactional
    public SupplierResponse create(SupplierRequest r) {
        return save(r,null);
    }

    @Transactional(readOnly=true)
    public List<SupplierResponse> all() {
        return repo.findAll().stream()
                .map(s -> mapper.toResponse(s,products.count(s.getId())))
                .toList();
    }

    @Transactional(readOnly=true)
    public SupplierResponse one(UUID id) {
        Supplier s = get(id);
        return mapper.toResponse(s,products.count(id));
    }

    @Transactional
    public SupplierResponse update(UUID id,SupplierRequest r) {
        Supplier s = get(id);
        s.setName(r.name());
        s.setEmail(r.email());
        s.setPhone(r.phone());
        s.setAddress(r.address());

        boolean deactivated = s.isActive() && !r.active();
        s.setActive(r.active());

        if(deactivated) {
            var supplierId = s.getId();
            var supplierName = s.getName();

            UUID eventId = UUID.nameUUIDFromBytes(
                    (supplierId+":deactivated:"+s.getVersion())
                            .getBytes(StandardCharsets.UTF_8));

            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {

                        Instant when = Instant.now();

                        var payload = new SupplierDeactivatedEvent(
                                supplierId,eventId,when,supplierName,
                                "Deactivated by operator");

                        var event = new MessageEnvelope<>(
                                eventId,"SupplierDeactivated",
                                when,supplierId,null,payload);

                        try {
                            kafka.send(
                                "supplier-deactivated-events",
                                supplierId.toString(),
                                jsonMapper.writeValueAsString(event)
                            ).get();
                        } catch(Exception ex) {
                            throw new IllegalStateException(
                                "Supplier deactivated but Kafka publication unconfirmed",
                                ex);
                        }
                    }
                });
        }

        return mapper.toResponse(s,products.count(id));
    }

    @Transactional
    public void delete(UUID id) {

        if(!repo.existsById(id)) {
            throw new ResourceNotFoundException(
                    "Supplier not found: "+id);
        }

        long count;

        try {
            count = productGrpcClient.count(id,false);
        } catch(StatusRuntimeException e) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Product Service unavailable",e);
        }

        if(count > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Supplier has products still on sale");
        }

        repo.deleteById(id);
    }

    private SupplierResponse save(SupplierRequest r,UUID id) {
        Supplier s = new Supplier(
                id,r.name(),r.email(),r.phone(),
                r.address(),r.active());

        s = repo.save(s);

        return mapper.toResponse(s,products.count(s.getId()));
    }

    private Supplier get(UUID id) {
        return repo.findById(id).orElseThrow(
                () -> new ResourceNotFoundException(
                        "Supplier not found: "+id));
    }
}