package com.eventiq.backend.wallet.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import com.eventiq.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A user's wallet balance. One-to-one with {@link User} — both referrers
 * (credited on lead unlock) and vendors (credited on refund) can hold a
 * balance, so this is keyed by user, not by role.
 *
 * Every balance mutation must go through {@link com.eventiq.backend.wallet.service.WalletService},
 * never by setting {@code balance} directly from outside that service — see
 * its Javadoc for the locking and idempotency guarantees that depend on
 * that discipline.
 */
@Entity
@Table(name = "wallets")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "balance", "currency"})
public class Wallet extends BaseAuditableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "balance", nullable = false, precision = 14, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "KES";
}
