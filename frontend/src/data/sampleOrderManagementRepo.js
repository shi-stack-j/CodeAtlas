export const SAMPLE_ORDER_REPO = {
  isSample: true,
  repository: {
    name: 'order-management-service',
    owner: 'acme-commerce',
    fullName: 'acme-commerce/order-management-service',
    branch: 'main',
    snapshotLabel: 'Sample Dataset · Phase 1 Preview',
    description:
      'Event-driven Order Management System built with Java 21 and Spring Boot. Handles order lifecycle transitions, idempotent payment authorization, inventory reservation, and transactional persistence.',
    techStack: ['Java 21', 'Spring Boot 3.4', 'Spring Data JPA', 'MySQL 8', 'Maven', 'Docker'],
    stats: {
      files: 11,
      modules: 5,
      endpoints: 4,
      entities: 2,
    },
  },
  fileTree: [
    {
      name: 'src',
      path: 'src',
      type: 'folder',
      children: [
        {
          name: 'main',
          path: 'src/main',
          type: 'folder',
          children: [
            {
              name: 'java/com/acme/orders',
              path: 'src/main/java/com/acme/orders',
              type: 'folder',
              children: [
                {
                  name: 'OrderManagementApplication.java',
                  path: 'src/main/java/com/acme/orders/OrderManagementApplication.java',
                  type: 'file',
                  layer: 'Bootstrap',
                },
                {
                  name: 'controller',
                  path: 'src/main/java/com/acme/orders/controller',
                  type: 'folder',
                  children: [
                    {
                      name: 'OrderController.java',
                      path: 'src/main/java/com/acme/orders/controller/OrderController.java',
                      type: 'file',
                      layer: 'Controller',
                    },
                  ],
                },
                {
                  name: 'service',
                  path: 'src/main/java/com/acme/orders/service',
                  type: 'folder',
                  children: [
                    {
                      name: 'OrderService.java',
                      path: 'src/main/java/com/acme/orders/service/OrderService.java',
                      type: 'file',
                      layer: 'Service',
                    },
                    {
                      name: 'PaymentGatewayClient.java',
                      path: 'src/main/java/com/acme/orders/service/PaymentGatewayClient.java',
                      type: 'file',
                      layer: 'Integration',
                    },
                  ],
                },
                {
                  name: 'domain',
                  path: 'src/main/java/com/acme/orders/domain',
                  type: 'folder',
                  children: [
                    {
                      name: 'Order.java',
                      path: 'src/main/java/com/acme/orders/domain/Order.java',
                      type: 'file',
                      layer: 'Domain',
                    },
                    {
                      name: 'OrderItem.java',
                      path: 'src/main/java/com/acme/orders/domain/OrderItem.java',
                      type: 'file',
                      layer: 'Domain',
                    },
                    {
                      name: 'OrderStatus.java',
                      path: 'src/main/java/com/acme/orders/domain/OrderStatus.java',
                      type: 'file',
                      layer: 'Domain',
                    },
                  ],
                },
                {
                  name: 'repository',
                  path: 'src/main/java/com/acme/orders/repository',
                  type: 'folder',
                  children: [
                    {
                      name: 'OrderRepository.java',
                      path: 'src/main/java/com/acme/orders/repository/OrderRepository.java',
                      type: 'file',
                      layer: 'Repository',
                    },
                  ],
                },
                {
                  name: 'dto',
                  path: 'src/main/java/com/acme/orders/dto',
                  type: 'folder',
                  children: [
                    {
                      name: 'CreateOrderRequest.java',
                      path: 'src/main/java/com/acme/orders/dto/CreateOrderRequest.java',
                      type: 'file',
                      layer: 'DTO',
                    },
                  ],
                },
              ],
            },
            {
              name: 'resources',
              path: 'src/main/resources',
              type: 'folder',
              children: [
                {
                  name: 'application.yml',
                  path: 'src/main/resources/application.yml',
                  type: 'file',
                  layer: 'Config',
                },
              ],
            },
          ],
        },
      ],
    },
    {
      name: 'pom.xml',
      path: 'pom.xml',
      type: 'file',
      layer: 'Build',
    },
  ],
  files: {
    'src/main/java/com/acme/orders/OrderManagementApplication.java': {
      path: 'src/main/java/com/acme/orders/OrderManagementApplication.java',
      language: 'java',
      layer: 'Bootstrap',
      summary: 'Spring Boot entry point enabling transaction management and REST API exposure.',
      code: `package com.acme.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OrderManagementApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderManagementApplication.class, args);
    }
}`,
    },
    'src/main/java/com/acme/orders/controller/OrderController.java': {
      path: 'src/main/java/com/acme/orders/controller/OrderController.java',
      language: 'java',
      layer: 'Controller',
      summary: 'REST controller exposing order creation, lookup, and cancellation endpoints under /api/orders.',
      code: `package com.acme.orders.controller;

import com.acme.orders.domain.Order;
import com.acme.orders.dto.CreateOrderRequest;
import com.acme.orders.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<Order> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        Order created = orderService.placeOrder(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<Order> getOrder(@PathVariable UUID orderId) {
        return ResponseEntity.ok(orderService.findById(orderId));
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<Order> cancelOrder(@PathVariable UUID orderId) {
        return ResponseEntity.ok(orderService.cancelOrder(orderId));
    }
}`,
    },
    'src/main/java/com/acme/orders/service/OrderService.java': {
      path: 'src/main/java/com/acme/orders/service/OrderService.java',
      language: 'java',
      layer: 'Service',
      summary: 'Coordinates order validation, pricing calculation, payment authorization, and repository persistence.',
      code: `package com.acme.orders.service;

import com.acme.orders.domain.Order;
import com.acme.orders.domain.OrderStatus;
import com.acme.orders.dto.CreateOrderRequest;
import com.acme.orders.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final PaymentGatewayClient paymentClient;

    public OrderService(OrderRepository orderRepository, PaymentGatewayClient paymentClient) {
        this.orderRepository = orderRepository;
        this.paymentClient = paymentClient;
    }

    @Transactional
    public Order placeOrder(CreateOrderRequest request) {
        Order order = Order.createPending(request.customerId(), request.items());
        Order saved = orderRepository.save(order);

        boolean authorized = paymentClient.authorize(saved.getId(), saved.getTotalAmount());
        saved.markPaymentResult(authorized ? OrderStatus.CONFIRMED : OrderStatus.PAYMENT_FAILED);

        return orderRepository.save(saved);
    }

    @Transactional(readOnly = true)
    public Order findById(UUID orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
    }

    @Transactional
    public Order cancelOrder(UUID orderId) {
        Order order = findById(orderId);
        order.cancel();
        return orderRepository.save(order);
    }
}`,
    },
    'src/main/java/com/acme/orders/service/PaymentGatewayClient.java': {
      path: 'src/main/java/com/acme/orders/service/PaymentGatewayClient.java',
      language: 'java',
      layer: 'Integration',
      summary: 'Outbound payment gateway adapter handling idempotent authorization requests.',
      code: `package com.acme.orders.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class PaymentGatewayClient {

    public boolean authorize(UUID orderId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        // Sample integration boundary for external payment provider call
        return orderId != null;
    }
}`,
    },
    'src/main/java/com/acme/orders/domain/Order.java': {
      path: 'src/main/java/com/acme/orders/domain/Order.java',
      language: 'java',
      layer: 'Domain',
      summary: 'Aggregate root representing a customer order, line items, and lifecycle state transitions.',
      code: `package com.acme.orders.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    private Instant createdAt;

    public static Order createPending(UUID customerId, List<OrderItem> items) {
        Order order = new Order();
        order.customerId = customerId;
        order.status = OrderStatus.PENDING;
        order.createdAt = Instant.now();
        order.totalAmount = items.stream()
                .map(OrderItem::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        items.forEach(item -> item.attachTo(order));
        order.items.addAll(items);
        return order;
    }

    public void markPaymentResult(OrderStatus nextStatus) {
        this.status = nextStatus;
    }

    public void cancel() {
        if (this.status == OrderStatus.SHIPPED) {
            throw new IllegalStateException("Shipped orders cannot be cancelled");
        }
        this.status = OrderStatus.CANCELLED;
    }

    public UUID getId() { return id; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public OrderStatus getStatus() { return status; }
}`,
    },
    'src/main/java/com/acme/orders/domain/OrderItem.java': {
      path: 'src/main/java/com/acme/orders/domain/OrderItem.java',
      language: 'java',
      layer: 'Domain',
      summary: 'JPA entity modeling individual SKU quantities and unit pricing within an order.',
      code: `package com.acme.orders.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    private String sku;
    private int quantity;
    private BigDecimal unitPrice;

    public void attachTo(Order order) {
        this.order = order;
    }

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}`,
    },
    'src/main/java/com/acme/orders/domain/OrderStatus.java': {
      path: 'src/main/java/com/acme/orders/domain/OrderStatus.java',
      language: 'java',
      layer: 'Domain',
      summary: 'Enumerates valid state transitions for an order lifecycle.',
      code: `package com.acme.orders.domain;

public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PAYMENT_FAILED,
    SHIPPED,
    CANCELLED
}`,
    },
    'src/main/java/com/acme/orders/repository/OrderRepository.java': {
      path: 'src/main/java/com/acme/orders/repository/OrderRepository.java',
      language: 'java',
      layer: 'Repository',
      summary: 'Spring Data JPA repository interface for querying and persisting Order aggregates.',
      code: `package com.acme.orders.repository;

import com.acme.orders.domain.Order;
import com.acme.orders.domain.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    List<Order> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    long countByStatus(OrderStatus status);
}`,
    },
    'src/main/java/com/acme/orders/dto/CreateOrderRequest.java': {
      path: 'src/main/java/com/acme/orders/dto/CreateOrderRequest.java',
      language: 'java',
      layer: 'DTO',
      summary: 'Validated request payload record for creating a new customer order.',
      code: `package com.acme.orders.dto;

import com.acme.orders.domain.OrderItem;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(
        @NotNull UUID customerId,
        @NotEmpty List<OrderItem> items
) {
}`,
    },
    'src/main/resources/application.yml': {
      path: 'src/main/resources/application.yml',
      language: 'yaml',
      layer: 'Config',
      summary: 'Spring Boot runtime configuration referencing MySQL 8 datasource variables.',
      code: `spring:
  application:
    name: order-management-service
  datasource:
    url: \${DB_URL}
    username: \${DB_USERNAME}
    password: \${DB_PASSWORD}
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate`,
    },
    'pom.xml': {
      path: 'pom.xml',
      language: 'xml',
      layer: 'Build',
      summary: 'Maven project descriptor defining Java 21, Spring Web, Data JPA, and MySQL dependencies.',
      code: `<project>
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.acme</groupId>
  <artifactId>order-management-service</artifactId>
  <version>1.0.0</version>
  <properties>
    <java.version>21</java.version>
  </properties>
</project>`,
    },
  },
  architecture: {
    nodes: [
      {
        id: 'order-controller',
        label: 'OrderController',
        layer: 'Controller',
        role: 'REST API Entry Point',
        filePath: 'src/main/java/com/acme/orders/controller/OrderController.java',
        description: 'Validates incoming HTTP payloads and delegates commands to OrderService.',
        dependencies: ['OrderService', 'CreateOrderRequest'],
        x: 16,
        y: 22,
      },
      {
        id: 'order-service',
        label: 'OrderService',
        layer: 'Service',
        role: 'Transactional Orchestrator',
        filePath: 'src/main/java/com/acme/orders/service/OrderService.java',
        description: 'Manages @Transactional order placement, payment authorization, and cancellation rules.',
        dependencies: ['OrderRepository', 'PaymentGatewayClient', 'Order'],
        x: 48,
        y: 22,
      },
      {
        id: 'payment-client',
        label: 'PaymentGatewayClient',
        layer: 'Integration',
        role: 'External Payment Adapter',
        filePath: 'src/main/java/com/acme/orders/service/PaymentGatewayClient.java',
        description: 'Encapsulates authorization calls to external payment infrastructure.',
        dependencies: ['External Payment API'],
        x: 80,
        y: 16,
      },
      {
        id: 'order-domain',
        label: 'Order Aggregate',
        layer: 'Domain',
        role: 'Core Entity & Invariants',
        filePath: 'src/main/java/com/acme/orders/domain/Order.java',
        description: 'Enforces lifecycle invariants such as blocking cancellation once shipped.',
        dependencies: ['OrderItem', 'OrderStatus'],
        x: 48,
        y: 66,
      },
      {
        id: 'order-repository',
        label: 'OrderRepository',
        layer: 'Repository',
        role: 'MySQL Persistence',
        filePath: 'src/main/java/com/acme/orders/repository/OrderRepository.java',
        description: 'Provides Spring Data JPA CRUD and customer order history queries.',
        dependencies: ['MySQL 8'],
        x: 80,
        y: 66,
      },
    ],
    edges: [
      { from: 'order-controller', to: 'order-service', label: 'delegates' },
      { from: 'order-service', to: 'payment-client', label: 'authorizes' },
      { from: 'order-service', to: 'order-domain', label: 'mutates' },
      { from: 'order-service', to: 'order-repository', label: 'persists' },
      { from: 'order-domain', to: 'order-repository', label: 'mapped entity' },
    ],
  },
  aiPreview: {
    notice: 'Static Sample Preview — Live AI codebase Q&A is planned for upcoming phases.',
    suggestedPrompts: [
      'How does OrderService handle order creation and payment?',
      'Where are order cancellation rules enforced?',
      'What is the entry point for incoming API requests?',
    ],
    initialMessages: [
      {
        id: 'msg-1',
        role: 'user',
        text: 'How does OrderService handle order creation and payment?',
      },
      {
        id: 'msg-2',
        role: 'assistant',
        text: 'In this sample architecture, POST /api/orders enters through OrderController.createOrder() and calls OrderService.placeOrder(). OrderService creates a PENDING Order aggregate, persists it via OrderRepository, requests authorization from PaymentGatewayClient, and updates the status to CONFIRMED or PAYMENT_FAILED within a @Transactional boundary.',
        referencedFiles: [
          'src/main/java/com/acme/orders/controller/OrderController.java',
          'src/main/java/com/acme/orders/service/OrderService.java',
        ],
      },
    ],
    cannedResponses: {
      'Where are order cancellation rules enforced?': {
        text: 'Domain invariants live directly inside the Order entity. OrderService.cancelOrder() loads the aggregate and calls order.cancel(), which rejects cancellation with an IllegalStateException if status equals OrderStatus.SHIPPED.',
        referencedFiles: [
          'src/main/java/com/acme/orders/domain/Order.java',
          'src/main/java/com/acme/orders/service/OrderService.java',
        ],
      },
      'What is the entry point for incoming API requests?': {
        text: 'OrderManagementApplication boots the Spring context, and OrderController maps /api/orders endpoints for creating orders (POST), fetching by UUID (GET), and cancelling orders (POST /{orderId}/cancel).',
        referencedFiles: [
          'src/main/java/com/acme/orders/OrderManagementApplication.java',
          'src/main/java/com/acme/orders/controller/OrderController.java',
        ],
      },
    },
  },
};
