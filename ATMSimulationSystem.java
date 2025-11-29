import java.util.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

class Transaction {
    private String type;
    private double amount;
    private double balanceAfter;
    private LocalDateTime timestamp;
    private String reference;
    private String status;

    public Transaction(String type, double amount, double balanceAfter) {
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.timestamp = LocalDateTime.now();
        this.reference = generateReference();
        this.status = "SUCCESS";
    }

    private String generateReference() {
        return "TXN" + System.currentTimeMillis() + (int) (Math.random() * 1000);
    }

    public String getType() {
        return type;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return String.format("%-25s | $%-10.2f | Balance: $%-10.2f | %s | Ref: %s",
                type, amount, balanceAfter, timestamp.format(formatter), reference);
    }
}

class Account {
    private String accountNumber;
    private String pinHash;
    private double balance;
    private String accountHolderName;
    private List<Transaction> transactionHistory;
    private String accountType;
    private LocalDateTime createdDate;
    private LocalDateTime lastLoginDate;
    private boolean isLocked;
    private double dailyWithdrawalLimit;
    private double dailyWithdrawn;
    private LocalDateTime lastWithdrawalResetDate;
    private String email;
    private String phone;
    private double interestRate;

    public Account(String accountNumber, String pin, double balance, String accountHolderName, String accountType) {
        this.accountNumber = accountNumber;
        this.pinHash = hashPin(pin);
        this.balance = balance;
        this.accountHolderName = accountHolderName;
        this.transactionHistory = new ArrayList<>();
        this.accountType = accountType;
        this.createdDate = LocalDateTime.now();
        this.isLocked = false;
        this.dailyWithdrawalLimit = accountType.equals("Savings") ? 5000.00 : 10000.00;
        this.dailyWithdrawn = 0;
        this.lastWithdrawalResetDate = LocalDateTime.now();
        this.interestRate = accountType.equals("Savings") ? 0.04 : 0.01;
    }

    private String hashPin(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(pin.getBytes());
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                hexString.append(String.format("%02x", b));
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            return pin; // Fallback
        }
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public double getBalance() {
        return balance;
    }

    public String getAccountHolderName() {
        return accountHolderName;
    }

    public String getAccountType() {
        return accountType;
    }

    public List<Transaction> getTransactionHistory() {
        return transactionHistory;
    }

    public LocalDateTime getCreatedDate() {
        return createdDate;
    }

    public LocalDateTime getLastLoginDate() {
        return lastLoginDate;
    }

    public boolean isLocked() {
        return isLocked;
    }

    public void setLocked(boolean locked) {
        this.isLocked = locked;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public boolean verifyPin(String inputPin) {
        return this.pinHash.equals(hashPin(inputPin));
    }

    public void updateLastLogin() {
        this.lastLoginDate = LocalDateTime.now();
    }

    private void resetDailyWithdrawalIfNeeded() {
        LocalDateTime now = LocalDateTime.now();
        if (lastWithdrawalResetDate.toLocalDate().isBefore(now.toLocalDate())) {
            dailyWithdrawn = 0;
            lastWithdrawalResetDate = now;
        }
    }

    public boolean changePin(String oldPin, String newPin) {
        if (verifyPin(oldPin) && newPin.matches("\\d{4,6}") && !newPin.equals(oldPin)) {
            this.pinHash = hashPin(newPin);
            return true;
        }
        return false;
    }

    public boolean withdraw(double amount) {
        resetDailyWithdrawalIfNeeded();

        if (amount <= 0 || amount > balance)
            return false;
        if (dailyWithdrawn + amount > dailyWithdrawalLimit) {
            System.out.println("Daily withdrawal limit exceeded! Remaining: $" +
                    (dailyWithdrawalLimit - dailyWithdrawn));
            return false;
        }

        balance -= amount;
        dailyWithdrawn += amount;
        transactionHistory.add(new Transaction("WITHDRAWAL", amount, balance));
        return true;
    }

    public boolean deposit(double amount) {
        if (amount <= 0)
            return false;
        balance += amount;
        transactionHistory.add(new Transaction("DEPOSIT", amount, balance));
        return true;
    }

    public boolean transfer(Account recipient, double amount) {
        if (amount <= 0 || amount > balance)
            return false;

        resetDailyWithdrawalIfNeeded();
        if (dailyWithdrawn + amount > dailyWithdrawalLimit) {
            System.out.println("Daily transfer limit exceeded!");
            return false;
        }

        balance -= amount;
        dailyWithdrawn += amount;
        recipient.balance += amount;
        transactionHistory.add(new Transaction("TRANSFER TO " + recipient.getAccountNumber(), amount, balance));
        recipient.transactionHistory
                .add(new Transaction("TRANSFER FROM " + this.accountNumber, amount, recipient.balance));
        return true;
    }

    public void applyInterest() {
        double interest = balance * (interestRate / 12);
        balance += interest;
        transactionHistory.add(new Transaction("INTEREST CREDIT", interest, balance));
    }

    public Map<String, Double> getTransactionSummary(int days) {
        Map<String, Double> summary = new HashMap<>();
        LocalDateTime cutoff = LocalDateTime.now().minusDays(days);

        for (Transaction t : transactionHistory) {
            if (t.getTimestamp().isAfter(cutoff)) {
                String type = t.getType().split(" ")[0];
                summary.put(type, summary.getOrDefault(type, 0.0) + t.getAmount());
            }
        }
        return summary;
    }
}

enum SessionState {
    LOGGED_OUT, AUTHENTICATING, AUTHENTICATED, PROCESSING_TRANSACTION, SESSION_TIMEOUT, LOCKED
}

class ATMSession {
    private Account currentAccount;
    private SessionState state;
    private int failedAttempts;
    private static final int MAX_ATTEMPTS = 3;
    private LocalDateTime sessionStartTime;
    private static final int SESSION_TIMEOUT_MINUTES = 5;

    public ATMSession() {
        this.state = SessionState.LOGGED_OUT;
        this.failedAttempts = 0;
    }

    public SessionState getState() {
        return state;
    }

    public void setState(SessionState state) {
        this.state = state;
    }

    public Account getCurrentAccount() {
        return currentAccount;
    }

    public boolean authenticate(Account account, String pin) {
        if (account.isLocked()) {
            System.out.println("\nAccount is locked! Contact customer service.");
            return false;
        }

        if (account.verifyPin(pin)) {
            this.currentAccount = account;
            setState(SessionState.AUTHENTICATED);
            failedAttempts = 0;
            sessionStartTime = LocalDateTime.now();
            account.updateLastLogin();
            return true;
        }

        failedAttempts++;
        if (failedAttempts >= MAX_ATTEMPTS) {
            System.out.println("\nToo many failed attempts! Account locked for security.");
            account.setLocked(true);
            setState(SessionState.LOCKED);
        }
        return false;
    }

    public boolean checkSessionTimeout() {
        if (state == SessionState.AUTHENTICATED && sessionStartTime != null) {
            long minutesElapsed = ChronoUnit.MINUTES.between(sessionStartTime, LocalDateTime.now());
            if (minutesElapsed >= SESSION_TIMEOUT_MINUTES) {
                System.out.println("\nSession timed out for security. Please login again.");
                logout();
                return true;
            }
        }
        return false;
    }

    public void refreshSession() {
        sessionStartTime = LocalDateTime.now();
    }

    public void logout() {
        this.currentAccount = null;
        this.state = SessionState.LOGGED_OUT;
        this.failedAttempts = 0;
        this.sessionStartTime = null;
    }

    public int getRemainingAttempts() {
        return MAX_ATTEMPTS - failedAttempts;
    }
}

class ATM {
    private Map<String, Account> accounts;
    private ATMSession session;
    private Scanner scanner;
    private List<String> systemLogs;

    public ATM() {
        this.accounts = new HashMap<>();
        this.session = new ATMSession();
        this.scanner = new Scanner(System.in);
        this.systemLogs = new ArrayList<>();

        // Pre-loaded demo accounts
        Account acc1 = new Account("ACC001", "1234", 5000.00, "John Doe", "Savings");
        acc1.setEmail("john@email.com");
        acc1.setPhone("555-0001");
        accounts.put("ACC001", acc1);

        Account acc2 = new Account("JANE2024", "5678", 10000.00, "Jane Smith", "Checking");
        acc2.setEmail("jane@email.com");
        acc2.setPhone("555-0002");
        accounts.put("JANE2024", acc2);

        Account acc3 = new Account("BOB999", "9999", 15000.00, "Bob Johnson", "Savings");
        accounts.put("BOB999", acc3);

        logEvent("ATM System initialized");
    }

    private void logEvent(String event) {
        systemLogs.add(LocalDateTime.now() + " - " + event);
    }

    public void start() {
        System.out.println("╔════════════════════════════════════════╗");
        System.out.println("║   WELCOME TO ADVANCED ATM SYSTEM      ║");
        System.out.println("║        Version 2.0 - Secure           ║");
        System.out.println("╚════════════════════════════════════════╝\n");

        while (true) {
            if (session.getState() == SessionState.LOGGED_OUT || session.getState() == SessionState.LOCKED) {
                showInitialMenu();
            } else if (session.getState() == SessionState.AUTHENTICATED) {
                if (!session.checkSessionTimeout()) {
                    showMainMenu();
                }
            }
        }
    }

    private void showInitialMenu() {
        System.out.println("┌────────────────────────────────────┐");
        System.out.println("│  1. Login                          │");
        System.out.println("│  2. Create Your Own Account        │");
        System.out.println("│  3. Forgot PIN                     │");
        System.out.println("│  4. View Demo Accounts             │");
        System.out.println("│  5. Exit                           │");
        System.out.println("└────────────────────────────────────┘");
        System.out.print("Choice: ");
        String choice = scanner.nextLine().trim();

        switch (choice) {
            case "1":
                login();
                break;
            case "2":
                createAccount();
                break;
            case "3":
                forgotPin();
                break;
            case "4":
                viewDemoAccounts();
                break;
            case "5":
                System.out.println("\nThank you for using our ATM. Goodbye!");
                System.exit(0);
                break;
            default:
                System.out.println("Invalid choice!\n");
        }
    }

    private void createAccount() {
        System.out.println("\n╔═══════════════════════════════════════════╗");
        System.out.println("║     CREATE YOUR OWN ACCOUNT              ║");
        System.out.println("╚═══════════════════════════════════════════╝");
        System.out.println("\nBuild your personalized banking account!");
        System.out.println("You can choose any account number format you like.\n");

        System.out.println("Examples of valid account numbers:");
        System.out.println("  • JOHN2024    • MYSAVINGS   • SMITH_ACC");
        System.out.println("  • LUCKY777    • ACC12345    • BUSINESS01\n");

        System.out.print("Full Name: ");
        String name = scanner.nextLine().trim();
        if (name.isEmpty()) {
            System.out.println("❌ Invalid name!\n");
            return;
        }

        System.out.print("\nYour Custom Account Number (min 3 chars): ");
        String accNum = scanner.nextLine().trim().toUpperCase();

        if (accNum.isEmpty() || accNum.length() < 3) {
            System.out.println("❌ Account number too short (minimum 3 characters)!\n");
            return;
        }

        if (accounts.containsKey(accNum)) {
            System.out.println("❌ Account number already exists! Try another.\n");
            return;
        }

        System.out.print("Create PIN (4-6 digits): ");
        String pin = scanner.nextLine().trim();
        if (!pin.matches("\\d{4,6}")) {
            System.out.println("❌ Invalid PIN! Must be 4-6 digits.\n");
            return;
        }

        System.out.print("Confirm PIN: ");
        String confirmPin = scanner.nextLine().trim();
        if (!pin.equals(confirmPin)) {
            System.out.println("❌ PINs don't match!\n");
            return;
        }

        System.out.print("\nEmail (optional, press Enter to skip): ");
        String email = scanner.nextLine().trim();

        System.out.print("Phone (optional, press Enter to skip): ");
        String phone = scanner.nextLine().trim();

        System.out.println("\n┌─── Choose Account Type ───┐");
        System.out.println("│ 1. Savings Account        │");
        System.out.println("│    • 4% annual interest   │");
        System.out.println("│    • $5,000 daily limit   │");
        System.out.println("│                           │");
        System.out.println("│ 2. Checking Account       │");
        System.out.println("│    • 1% annual interest   │");
        System.out.println("│    • $10,000 daily limit  │");
        System.out.println("└───────────────────────────┘");
        System.out.print("Choice (1 or 2): ");
        String typeChoice = scanner.nextLine().trim();
        String accountType = typeChoice.equals("1") ? "Savings" : "Checking";

        System.out.print("\nInitial Deposit (minimum $100.00): $");
        try {
            double deposit = Double.parseDouble(scanner.nextLine().trim());
            if (deposit < 100) {
                System.out.println("❌ Minimum deposit is $100.00!\n");
                return;
            }

            Account newAccount = new Account(accNum, pin, deposit, name, accountType);
            if (!email.isEmpty())
                newAccount.setEmail(email);
            if (!phone.isEmpty())
                newAccount.setPhone(phone);
            accounts.put(accNum, newAccount);

            System.out.println("\n╔═══════════════════════════════════════════╗");
            System.out.println("║   ✓ ACCOUNT CREATED SUCCESSFULLY!        ║");
            System.out.println("╚═══════════════════════════════════════════╝");
            System.out.println("\n📋 Account Details:");
            System.out.println("─────────────────────────────────────────────");
            System.out.println("Account Holder : " + name);
            System.out.println("Account Number : " + accNum);
            System.out.println("Account Type   : " + accountType);
            System.out.printf("Opening Balance: $%.2f\n", deposit);
            System.out.println("Daily Limit    : $" + (accountType.equals("Savings") ? "5,000" : "10,000"));
            System.out.println("Interest Rate  : " + (accountType.equals("Savings") ? "4%" : "1%") + " annually");
            System.out.println("─────────────────────────────────────────────");
            System.out.println("\n💡 Remember your account number and PIN!");
            System.out.println("   You can now login with these credentials.\n");

            logEvent("New account created: " + accNum + " by " + name);
        } catch (Exception e) {
            System.out.println("❌ Invalid amount!\n");
        }
    }

    private void viewDemoAccounts() {
        System.out.println("\n╔═══════════════════════════════════════════╗");
        System.out.println("║        DEMO ACCOUNTS (FOR TESTING)       ║");
        System.out.println("╚═══════════════════════════════════════════╝\n");
        System.out.println("Try these pre-loaded accounts to test the system:\n");

        System.out.println("┌─────────────────────────────────────────┐");
        System.out.println("│ Account: ACC001                         │");
        System.out.println("│ PIN: 1234                               │");
        System.out.println("│ Holder: John Doe                        │");
        System.out.println("│ Type: Savings | Balance: $5,000.00      │");
        System.out.println("└─────────────────────────────────────────┘\n");

        System.out.println("┌─────────────────────────────────────────┐");
        System.out.println("│ Account: JANE2024                       │");
        System.out.println("│ PIN: 5678                               │");
        System.out.println("│ Holder: Jane Smith                      │");
        System.out.println("│ Type: Checking | Balance: $10,000.00    │");
        System.out.println("└─────────────────────────────────────────┘\n");

        System.out.println("┌─────────────────────────────────────────┐");
        System.out.println("│ Account: BOB999                         │");
        System.out.println("│ PIN: 9999                               │");
        System.out.println("│ Holder: Bob Johnson                     │");
        System.out.println("│ Type: Savings | Balance: $15,000.00     │");
        System.out.println("└─────────────────────────────────────────┘\n");

        System.out.println("💡 Use these accounts to test transfers and other features!\n");
    }

    private boolean login() {
        System.out.println("\n╔════ LOGIN ════╗");
        System.out.print("Account Number: ");
        String accNum = scanner.nextLine().trim().toUpperCase();

        Account account = accounts.get(accNum);
        if (account == null) {
            System.out.println("Account not found!\n");
            logEvent("Failed login attempt - account not found: " + accNum);
            return false;
        }

        System.out.print("PIN: ");
        String pin = scanner.nextLine().trim();

        if (session.authenticate(account, pin)) {
            System.out.println("\n✓ Login successful!");
            System.out.println("Welcome back, " + account.getAccountHolderName() + "!");
            if (account.getLastLoginDate() != null) {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm");
                System.out.println("Last login: " + account.getLastLoginDate().format(formatter));
            }
            System.out.println();
            logEvent("Successful login: " + accNum);
            return true;
        }

        System.out.println("✗ Incorrect PIN! Remaining attempts: " + session.getRemainingAttempts() + "\n");
        logEvent("Failed login attempt: " + accNum);
        return false;
    }

    private void forgotPin() {
        System.out.println("\n╔════ FORGOT PIN ════╗");
        System.out.print("Account Number: ");
        String accNum = scanner.nextLine().trim().toUpperCase();

        Account account = accounts.get(accNum);
        if (account == null) {
            System.out.println("Account not found!\n");
            return;
        }

        System.out.print("Email: ");
        String email = scanner.nextLine().trim();

        if (account.getEmail() != null && account.getEmail().equals(email)) {
            System.out.println("\n✓ Identity verified!");
            System.out.println("(In real system, PIN reset link would be sent to email)");
            System.out.println("For demo: You can contact support with account number.\n");
        } else {
            System.out.println("✗ Email doesn't match our records!\n");
        }
    }

    private void showMainMenu() {
        session.refreshSession();
        Account acc = session.getCurrentAccount();

        System.out.println("╔════════════════════════════════════════╗");
        System.out.println("║  Account: " + String.format("%-28s", acc.getAccountNumber()) + "║");
        System.out.println("║  Balance: $" + String.format("%-26.2f", acc.getBalance()) + "║");
        System.out.println("╠════════════════════════════════════════╣");
        System.out.println("║  1. Check Balance                      ║");
        System.out.println("║  2. Withdraw Cash                      ║");
        System.out.println("║  3. Deposit Cash                       ║");
        System.out.println("║  4. Transfer Funds                     ║");
        System.out.println("║  5. Transaction History                ║");
        System.out.println("║  6. Account Summary                    ║");
        System.out.println("║  7. Change PIN                         ║");
        System.out.println("║  8. Apply Interest                     ║");
        System.out.println("║  9. Mini Statement                     ║");
        System.out.println("║  10. Account Details                   ║");
        System.out.println("║  11. Logout                            ║");
        System.out.println("╚════════════════════════════════════════╝");
        System.out.print("Choice: ");

        String choice = scanner.nextLine().trim();

        switch (choice) {
            case "1":
                checkBalance();
                break;
            case "2":
                withdraw();
                break;
            case "3":
                deposit();
                break;
            case "4":
                transfer();
                break;
            case "5":
                viewHistory();
                break;
            case "6":
                accountSummary();
                break;
            case "7":
                changePin();
                break;
            case "8":
                applyInterest();
                break;
            case "9":
                miniStatement();
                break;
            case "10":
                accountDetails();
                break;
            case "11":
                logout();
                break;
            default:
                System.out.println("Invalid choice!\n");
        }
    }

    private void checkBalance() {
        Account acc = session.getCurrentAccount();
        System.out.println("\n╔════ BALANCE INQUIRY ════╗");
        System.out.printf("Account Type: %s\n", acc.getAccountType());
        System.out.printf("Current Balance: $%.2f\n", acc.getBalance());
        System.out.println("═══════════════════════════\n");
    }

    private void withdraw() {
        System.out.println("\n╔════ CASH WITHDRAWAL ════╗");
        System.out.println("Quick amounts:");
        System.out.println("1. $20    2. $50    3. $100");
        System.out.println("4. $200   5. $500   6. Custom");
        System.out.print("Choice: ");

        String choice = scanner.nextLine().trim();
        double amount = 0;

        switch (choice) {
            case "1":
                amount = 20;
                break;
            case "2":
                amount = 50;
                break;
            case "3":
                amount = 100;
                break;
            case "4":
                amount = 200;
                break;
            case "5":
                amount = 500;
                break;
            case "6":
                System.out.print("Enter amount: $");
                try {
                    amount = Double.parseDouble(scanner.nextLine().trim());
                } catch (Exception e) {
                    System.out.println("Invalid amount!\n");
                    return;
                }
                break;
            default:
                System.out.println("Invalid choice!\n");
                return;
        }

        if (session.getCurrentAccount().withdraw(amount)) {
            System.out.printf("\n✓ Withdrawal successful!");
            System.out.printf("\nAmount: $%.2f", amount);
            System.out.printf("\nNew Balance: $%.2f\n\n", session.getCurrentAccount().getBalance());
            logEvent("Withdrawal: $" + amount + " from " + session.getCurrentAccount().getAccountNumber());
        } else {
            System.out.println("\n✗ Withdrawal failed! Check balance or daily limit.\n");
        }
    }

    private void deposit() {
        System.out.println("\n╔════ CASH DEPOSIT ════╗");
        System.out.print("Amount: $");
        try {
            double amount = Double.parseDouble(scanner.nextLine().trim());
            if (session.getCurrentAccount().deposit(amount)) {
                System.out.printf("\n✓ Deposit successful!");
                System.out.printf("\nAmount: $%.2f", amount);
                System.out.printf("\nNew Balance: $%.2f\n\n", session.getCurrentAccount().getBalance());
                logEvent("Deposit: $" + amount + " to " + session.getCurrentAccount().getAccountNumber());
            } else {
                System.out.println("\n✗ Deposit failed!\n");
            }
        } catch (Exception e) {
            System.out.println("Invalid amount!\n");
        }
    }

    private void transfer() {
        System.out.println("\n╔════ FUND TRANSFER ════╗");
        System.out.print("Recipient Account Number: ");
        String recipientNum = scanner.nextLine().trim().toUpperCase();

        Account recipient = accounts.get(recipientNum);
        if (recipient == null || recipientNum.equals(session.getCurrentAccount().getAccountNumber())) {
            System.out.println("Invalid recipient account!\n");
            return;
        }

        System.out.println("Recipient: " + recipient.getAccountHolderName());
        System.out.print("Amount: $");
        try {
            double amount = Double.parseDouble(scanner.nextLine().trim());
            System.out.print("Confirm transfer? (Y/N): ");
            String confirm = scanner.nextLine().trim().toUpperCase();

            if (confirm.equals("Y")) {
                if (session.getCurrentAccount().transfer(recipient, amount)) {
                    System.out.printf("\n✓ Transfer successful!");
                    System.out.printf("\nAmount: $%.2f", amount);
                    System.out.printf("\nTo: %s", recipient.getAccountHolderName());
                    System.out.printf("\nNew Balance: $%.2f\n\n", session.getCurrentAccount().getBalance());
                    logEvent("Transfer: $" + amount + " from " + session.getCurrentAccount().getAccountNumber()
                            + " to " + recipientNum);
                } else {
                    System.out.println("\n✗ Transfer failed! Check balance or daily limit.\n");
                }
            } else {
                System.out.println("Transfer cancelled.\n");
            }
        } catch (Exception e) {
            System.out.println("Invalid amount!\n");
        }
    }

    private void viewHistory() {
        System.out.println("\n╔════ TRANSACTION HISTORY ════╗");
        List<Transaction> history = session.getCurrentAccount().getTransactionHistory();

        if (history.isEmpty()) {
            System.out.println("No transactions found.\n");
        } else {
            System.out.print("Show last (default 10): ");
            String input = scanner.nextLine().trim();
            int limit = input.isEmpty() ? 10 : Integer.parseInt(input);

            int start = Math.max(0, history.size() - limit);
            for (int i = start; i < history.size(); i++) {
                System.out.println(history.get(i));
            }
            System.out.println();
        }
    }

    private void accountSummary() {
        Account acc = session.getCurrentAccount();
        System.out.println("\n╔════ ACCOUNT SUMMARY ════╗");
        System.out.print("Period (days, default 30): ");
        String input = scanner.nextLine().trim();
        int days = input.isEmpty() ? 30 : Integer.parseInt(input);

        Map<String, Double> summary = acc.getTransactionSummary(days);
        System.out.println("\nLast " + days + " days:");
        System.out.println("─────────────────────────");

        if (summary.isEmpty()) {
            System.out.println("No transactions in this period.");
        } else {
            summary.forEach((type, total) -> System.out.printf("%s: $%.2f\n", type, total));
        }
        System.out.println();
    }

    private void miniStatement() {
        System.out.println("\n╔════ MINI STATEMENT ════╗");
        List<Transaction> history = session.getCurrentAccount().getTransactionHistory();

        int limit = Math.min(5, history.size());
        int start = Math.max(0, history.size() - limit);

        for (int i = start; i < history.size(); i++) {
            System.out.println(history.get(i));
        }
        System.out.printf("\nCurrent Balance: $%.2f\n\n", session.getCurrentAccount().getBalance());
    }

    private void accountDetails() {
        Account acc = session.getCurrentAccount();
        System.out.println("\n╔════ ACCOUNT DETAILS ════╗");
        System.out.println("Account Number: " + acc.getAccountNumber());
        System.out.println("Account Holder: " + acc.getAccountHolderName());
        System.out.println("Account Type: " + acc.getAccountType());
        System.out.printf("Current Balance: $%.2f\n", acc.getBalance());

        if (acc.getEmail() != null) {
            System.out.println("Email: " + acc.getEmail());
        }
        if (acc.getPhone() != null) {
            System.out.println("Phone: " + acc.getPhone());
        }

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
        System.out.println("Account Created: " + acc.getCreatedDate().format(formatter));
        System.out.println("Total Transactions: " + acc.getTransactionHistory().size());
        System.out.println("═══════════════════════════\n");
    }

    private void changePin() {
        System.out.println("\n╔════ CHANGE PIN ════╗");
        System.out.print("Current PIN: ");
        String oldPin = scanner.nextLine().trim();
        System.out.print("New PIN (4-6 digits): ");
        String newPin = scanner.nextLine().trim();
        System.out.print("Confirm New PIN: ");
        String confirmPin = scanner.nextLine().trim();

        if (!newPin.equals(confirmPin)) {
            System.out.println("✗ PINs don't match!\n");
            return;
        }

        if (session.getCurrentAccount().changePin(oldPin, newPin)) {
            System.out.println("✓ PIN changed successfully!\n");
            logEvent("PIN changed for account: " + session.getCurrentAccount().getAccountNumber());
        } else {
            System.out.println("✗ PIN change failed! Check current PIN and new PIN format.\n");
        }
    }

    private void applyInterest() {
        Account acc = session.getCurrentAccount();
        double oldBalance = acc.getBalance();
        acc.applyInterest();
        double interest = acc.getBalance() - oldBalance;

        System.out.println("\n╔════ INTEREST APPLIED ════╗");
        System.out.printf("Interest Earned: $%.2f\n", interest);
        System.out.printf("New Balance: $%.2f\n\n", acc.getBalance());
        logEvent("Interest applied to account: " + acc.getAccountNumber());
    }

    private void logout() {
        System.out.println("\n✓ Logged out successfully!");
        System.out.println("Thank you for using our ATM.\n");
        session.logout();
        logEvent("User logged out");
    }
}

public class ATMSimulationSystem {
    public static void main(String[] args) {
        ATM atm = new ATM();
        atm.start();
    }
}
