package com.monerosheild.model;

import java.math.BigDecimal;

public class Account {
    private String accountId;
    private String ownerName;
    private String accountType; // PERSONAL, MERCHANT, SHELL_CORP
    private BigDecimal balance;
    private String currency;
    private String riskTier;

    public Account(String accountId, String ownerName, String accountType, BigDecimal balance, String currency, String riskTier) {
        this.accountId = accountId;
        this.ownerName = ownerName;
        this.accountType = accountType;
        this.balance = balance;
        this.currency = currency;
        this.riskTier = riskTier;
    }

    public String getAccountId() { return accountId; }
    public String getOwnerName() { return ownerName; }
    public String getAccountType() { return accountType; }
    public BigDecimal getBalance() { return balance; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }
    public String getCurrency() { return currency; }
    public String getRiskTier() { return riskTier; }
}
