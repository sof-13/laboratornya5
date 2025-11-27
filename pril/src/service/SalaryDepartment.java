package service;

import model.WorkType;
import model.PayStrategy;
import model.BasePayStrategy;
import model.BonusPayStrategy;

import javax.swing.JOptionPane;
import java.sql.*;
import java.util.*;

public class SalaryDepartment {
    private List<WorkType> workTypes;
    private Set<String> workNames;
    private static final String DB_URL = "jdbc:sqlite:./data/salary.db";

    public SalaryDepartment() {
        this.workTypes = new ArrayList<>();
        this.workNames = new HashSet<>();
        initializeDatabase();
        loadDataFromDatabase();
    }

    private void initializeDatabase() {
        java.io.File dataDir = new java.io.File("./data");
        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }
        String sql = """
            CREATE TABLE IF NOT EXISTS work_types (
                name TEXT PRIMARY KEY,
                type TEXT NOT NULL CHECK(type IN ('base', 'bonus')),
                base_rate REAL NOT NULL,
                bonus_percent REAL DEFAULT 0
            );
            """;
        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Ошибка инициализации базы данных: " + e.getMessage());
        }
    }

    private void loadDataFromDatabase() {
        String sql = "SELECT name, type, base_rate, bonus_percent FROM work_types ORDER BY name";
        workTypes.clear();
        workNames.clear();
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                String name = rs.getString("name");
                String type = rs.getString("type");
                double baseRate = rs.getDouble("base_rate");
                double bonusPercent = rs.getDouble("bonus_percent");
                PayStrategy strategy;
                if ("base".equals(type)) {
                    strategy = new BasePayStrategy(baseRate);
                } else {
                    strategy = new BonusPayStrategy(baseRate, bonusPercent);
                }
                addWorkTypeUnsafe(name, strategy);
            }
        } catch (SQLException | InvalidPayException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Ошибка загрузки данных из базы: " + e.getMessage());
        }
    }

    public void addWorkType(String name, PayStrategy strategy) throws InvalidPayException {
        if (name == null || name.trim().isEmpty()) {
            throw new InvalidPayException("Название работы не может быть пустым!");
        }
        String trimmedName = name.trim();
        if (workNames.contains(trimmedName)) {
            throw new InvalidPayException("Работа с названием '" + trimmedName + "' уже существует!");
        }
        String type = (strategy instanceof BasePayStrategy) ? "base" : "bonus";
        double baseRate = strategy instanceof BasePayStrategy ?
                ((BasePayStrategy) strategy).getBaseRate() :
                ((BonusPayStrategy) strategy).getBaseRate();
        double bonusPercent = (strategy instanceof BonusPayStrategy) ?
                ((BonusPayStrategy) strategy).getBonusPercent() : 0.0;

        String sql = "INSERT INTO work_types(name, type, base_rate, bonus_percent) VALUES (?, ?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, trimmedName);
            pstmt.setString(2, type);
            pstmt.setDouble(3, baseRate);
            pstmt.setDouble(4, bonusPercent);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
            throw new InvalidPayException("Не удалось сохранить в базу: " + e.getMessage());
        }
        workTypes.add(new WorkType(trimmedName, strategy));
        workNames.add(trimmedName);
    }

    public void removeWorkType(String name) {
        String n = name.trim();
        String sql = "DELETE FROM work_types WHERE name = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, n);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Ошибка удаления из базы: " + e.getMessage());
        }
        workTypes.removeIf(wt -> wt.getName().equals(n));
        workNames.remove(n);
    }

    public void updateWorkType(String oldName, String newName, PayStrategy newStrategy) throws InvalidPayException {
        removeWorkType(oldName);
        addWorkType(newName, newStrategy);
    }

    public void clearDatabase() {
        String sql = "DELETE FROM work_types";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
            workTypes.clear();
            workNames.clear();
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Ошибка очистки базы данных: " + e.getMessage());
        }
    }

    public boolean isWorkExists(String name) {
        return workNames.contains(name);
    }

    public double getAveragePay() throws InvalidPayException {
        if (workTypes.isEmpty()) {
            throw new InvalidPayException("Нет данных для расчёта средней оплаты.");
        }
        double total = 0;
        for (WorkType wt : workTypes) {
            total += wt.getPay();
        }
        return total / workTypes.size();
    }

    public List<WorkType> getWorkTypes() {
        return new ArrayList<>(workTypes);
    }

    public WorkType findWorkType(String name) {
        return workTypes.stream().filter(wt -> wt.getName().equals(name.trim())).findFirst().orElse(null);
    }

    private void addWorkTypeUnsafe(String name, PayStrategy strategy) throws InvalidPayException {
        workTypes.add(new WorkType(name, strategy));
        workNames.add(name);
    }
}