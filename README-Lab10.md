# Lab 10 — gRPC

Carlos Centeio — a22207219  
Computação Distribuída — 2026/2027

## Objetivo

Implementar a comunicação síncrona entre o Supplier Service e o Product Service através de gRPC, para impedir a eliminação de fornecedores com produtos ainda à venda. A API REST e as funcionalidades Kafka dos laboratórios anteriores foram mantidas.

## Implementação

- Contrato `product_query.proto` nos dois módulos, com o RPC unary `CountProductsBySupplier`, o UUID do fornecedor, o filtro `discontinued` e a contagem como resposta.
- Product Service: API REST na porta 8081 e servidor gRPC na porta 9090, com acesso à mesma base PostgreSQL.
- Supplier Service: API REST na porta 8082 e cliente gRPC criado com `GrpcChannelFactory`, configurado para `product-service:9090` na rede Docker. Cada chamada de contagem tem um deadline de dois segundos.
- O DELETE de um fornecedor consulta o número de produtos não descontinuados. Se for superior a zero, devolve HTTP 409. Se a chamada gRPC falhar, devolve HTTP 503 e não elimina o fornecedor. Com contagem zero, permite a eliminação (HTTP 204 no teste realizado).

## Execução

Na raiz do projeto, com Docker Desktop ativo e `.env` configurado a partir de `.env.example`:

```powershell
docker compose up -d --build
docker compose ps
```

Listar serviços gRPC:

```powershell
docker run --rm ghcr.io/fullstorydev/grpcurl -plaintext host.docker.internal:9090 list
```

Exemplo de contagem para um UUID sem produtos associados:

```powershell
'{"supplierId":"00000000-0000-0000-0000-000000000001","discontinued":false}' | docker run --rm -i ghcr.io/fullstorydev/grpcurl -plaintext -emit-defaults -d '@' host.docker.internal:9090 cd.product.v1.ProductQueryService/CountProductsBySupplier
```

Executar o novo teste automatizado, usando Maven e Java 25 em Docker:

```powershell
docker run --rm -v "${PWD}:/build" -w /build maven:3.9.16-eclipse-temurin-25 mvn -B -pl product-service -am "-Dtest=ProductQueryGrpcIntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

## Resultados observados em 13/12/2026

| Teste | Resultado |
|---|---|
| Listagem de serviços gRPC | ProductQueryService, Health, ServerReflection |
| Contagem sem produtos | 0 |
| Contagem com um produto não descontinuado | 1 |
| Contagem de produtos descontinuados nesse fornecedor | 0 |
| DELETE de fornecedor com produto à venda | HTTP 409 |
| DELETE com Product Service parado | HTTP 503 |
| Recuperação do Product Service | UP |
| DELETE do produto de teste | HTTP 204 |
| Contagem após eliminação do produto | 0 |
| DELETE do fornecedor de teste | HTTP 204 |
| Testes automatizados gRPC | 4 executados, 0 falhas, 0 erros, 0 ignorados; BUILD SUCCESS |

Os quatro testes automatizados verificam contagem de produtos ativos, descontinuados, contagem zero e UUID inválido. Iniciam um servidor gRPC real numa porta aleatória e utilizam Mockito para simular o ProductService. Não testam diretamente o PostgreSQL; os testes manuais exercitam a aplicação com a base de dados real. A suite completa dos laboratórios anteriores não foi validada nesta execução.

Evidências: [transcrição dos testes manuais](evidence/grpcurl.txt) e [resultado Maven](evidence/maven-tests.txt).

## Comparação REST e gRPC

No Lab 4, a comunicação HTTP utiliza JSON. É fácil de testar com curl, de ler e de integrar com aplicações web. Em gRPC, o contrato é definido num ficheiro `.proto` e o Maven gera as classes e os stubs Java usados pelos dois serviços. O Protobuf usa uma representação binária, geralmente mais compacta que JSON, e o HTTP/2 permite multiplexar chamadas numa ligação.

Para a consulta interna de contagem, gRPC é uma escolha adequada porque existe uma operação bem definida, com tipos explícitos, e o cliente precisa da resposta antes de permitir o DELETE. O deadline evita uma espera indefinida. REST continua adequado à API pública e às consultas feitas através do browser. Não foram efetuadas medições comparativas de desempenho, pelo que não se pode quantificar a diferença de velocidade neste trabalho.

O gRPC também exige ferramentas específicas de diagnóstico e gestão da compatibilidade do contrato. As duas cópias do `.proto` têm de permanecer consistentes. A comunicação continua síncrona e depende da disponibilidade do Product Service; não resolve por si só condições de corrida entre a contagem e a eliminação. Kafka continua indicado para eventos que não precisam de uma resposta imediata. Neste laboratório o canal gRPC é plaintext; num ambiente de produção seria necessário proteger a comunicação com TLS e restringir o acesso à porta.
