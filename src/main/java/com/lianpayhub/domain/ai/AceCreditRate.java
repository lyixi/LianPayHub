package com.lianpayhub.domain.ai;

import com.lianpayhub.domain.BaseEntity;
import java.math.BigDecimal;
import jakarta.persistence.*;

@Entity
@Table(name = "ace_credit_rate", indexes = {
        @Index(name = "uk_ace_credit_rate_source", columnList = "source_id", unique = true)
})
public class AceCreditRate extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_id", nullable = false, length = 64)
    private String sourceId;

    @Column(name = "credit_amount", nullable = false, precision = 18, scale = 6)
    private BigDecimal amount;

    @Column(name = "price_amount", nullable = false, precision = 18, scale = 6)
    private BigDecimal price;

    @Column(name = "unit_rate", nullable = false, precision = 18, scale = 8)
    private BigDecimal rate;

    protected AceCreditRate() {}

    public AceCreditRate(String sourceId, BigDecimal amount, BigDecimal price, BigDecimal rate) {
        update(amount, price, rate);
        this.sourceId = sourceId;
    }

    public void update(BigDecimal amount, BigDecimal price, BigDecimal rate) {
        this.amount = amount;
        this.price = price;
        this.rate = rate;
    }

    public Long getId() { return id; }
    public String getSourceId() { return sourceId; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getRate() { return rate; }
}
