package com.airexon.trainertrack.importer;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.audit.AuditAction;
import com.airexon.trainertrack.audit.AuditService;
import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.branch.QrCodes;
import com.airexon.trainertrack.branch.dto.BranchDtos.BranchRequest;
import com.airexon.trainertrack.common.ApiException;
import com.airexon.trainertrack.importer.ImportDtos.ImportResult;
import com.airexon.trainertrack.importer.ImportDtos.RowResult;
import com.airexon.trainertrack.user.PasswordPolicy;
import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;
import com.airexon.trainertrack.user.dto.TrainerDtos.CreateTrainerRequest;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/**
 * CSV import for trainers and branches. Every row is checked with the same rules as the forms,
 * plus duplicates inside the file and against existing data. Import is all-or-nothing.
 */
@Service
public class ImportService {

    static final List<String> TRAINER_COLUMNS = List.of("full_name", "email", "phone", "password");
    static final Set<String> TRAINER_REQUIRED = Set.of("full_name", "email");
    static final List<String> BRANCH_COLUMNS = List.of("code", "name", "address", "latitude", "longitude",
            "radius_meters");
    static final Set<String> BRANCH_REQUIRED = Set.of("code", "name", "latitude", "longitude", "radius_meters");

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PW_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";

    private final UserRepository users;
    private final BranchRepository branches;
    private final PasswordEncoder encoder;
    private final Validator validator;
    private final AuditService audit;

    public ImportService(UserRepository users, BranchRepository branches, PasswordEncoder encoder,
            Validator validator, AuditService audit) {
        this.audit = audit;
        this.users = users;
        this.branches = branches;
        this.encoder = encoder;
        this.validator = validator;
    }

    /** A parsed file: header-to-index map plus data rows with their line numbers. */
    private record Sheet(Map<String, Integer> index, List<String> columns, List<List<String>> rows) {
        String get(List<String> row, String col) {
            Integer i = index.get(col);
            return i == null || i >= row.size() ? "" : row.get(i).trim();
        }
    }

    private static Sheet read(String csv, List<String> allowed, Set<String> required) {
        List<List<String>> all;
        try {
            all = CsvParser.parse(csv);
        } catch (CsvParser.CsvException e) {
            throw ApiException.badRequest("CSV_MALFORMED", e.getMessage());
        }
        if (all.isEmpty()) {
            throw ApiException.badRequest("CSV_EMPTY", "The file is empty");
        }
        Map<String, Integer> index = new LinkedHashMap<>();
        List<String> header = all.get(0);
        for (int i = 0; i < header.size(); i++) {
            String h = header.get(i).trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!allowed.contains(h)) {
                throw ApiException.badRequest("CSV_BAD_HEADER", "Unknown column '" + header.get(i).trim()
                        + "'. Allowed columns: " + String.join(", ", allowed));
            }
            if (index.putIfAbsent(h, i) != null) {
                throw ApiException.badRequest("CSV_BAD_HEADER", "Column '" + h + "' appears twice");
            }
        }
        for (String r : required) {
            if (!index.containsKey(r)) {
                throw ApiException.badRequest("CSV_BAD_HEADER", "Missing required column '" + r + "'");
            }
        }
        List<List<String>> data = all.subList(1, all.size());
        if (data.isEmpty()) {
            throw ApiException.badRequest("CSV_EMPTY", "The file has a header but no rows");
        }
        if (data.size() > ImportDtos.MAX_ROWS) {
            throw ApiException.badRequest("CSV_TOO_MANY_ROWS", "At most " + ImportDtos.MAX_ROWS
                    + " rows per import (this file has " + data.size() + ")");
        }
        for (int i = 0; i < data.size(); i++) {
            if (data.get(i).size() > header.size()) {
                throw ApiException.badRequest("CSV_MALFORMED", "Row " + (i + 2) + " has more values than the header");
            }
        }
        return new Sheet(index, allowed.stream().filter(index::containsKey).toList(), data);
    }

    private <T> List<String> violations(T dto) {
        List<String> out = new ArrayList<>();
        for (ConstraintViolation<T> v : validator.validate(dto)) {
            out.add(v.getPropertyPath() + ": " + v.getMessage());
        }
        out.sort(String::compareTo);
        return out;
    }

    @Transactional
    public ImportResult importTrainers(String csv, boolean dryRun) {
        Sheet sheet = read(csv, TRAINER_COLUMNS, TRAINER_REQUIRED);
        Set<String> seen = new HashSet<>();
        List<RowResult> results = new ArrayList<>();
        List<CreateTrainerRequest> valid = new ArrayList<>();
        int line = 1;
        for (List<String> row : sheet.rows()) {
            line++;
            String email = sheet.get(row, "email").toLowerCase(Locale.ROOT);
            String password = sheet.get(row, "password");
            boolean generate = password.isEmpty();
            CreateTrainerRequest req = new CreateTrainerRequest(sheet.get(row, "full_name"), email,
                    sheet.get(row, "phone"), generate ? "Generated1" : password);
            List<String> errors = violations(req);
            if (!generate) {
                try {
                    PasswordPolicy.check(password);
                } catch (ApiException e) {
                    errors.add("password: " + e.getMessage());
                }
            }
            if (!email.isEmpty() && !seen.add(email)) {
                errors.add("email: appears more than once in this file");
            } else if (!email.isEmpty() && users.existsByEmailIgnoreCase(email)) {
                errors.add("email: a user with this email already exists");
            }
            results.add(new RowResult(line, mask(row, sheet, "password"), errors, null));
            if (errors.isEmpty()) {
                valid.add(generate ? new CreateTrainerRequest(req.fullName(), email, req.phone(), null) : req);
            }
        }
        return finish(dryRun, sheet, results, () -> {
            List<RowResult> out = new ArrayList<>();
            int i = 0;
            for (RowResult r : results) {
                CreateTrainerRequest req = valid.get(i++);
                String pw = req.password() == null ? generatePassword() : req.password();
                users.save(new User(req.fullName().trim(), req.email(), blankToNull(req.phone()), encoder.encode(pw),
                        Role.TRAINER));
                out.add(new RowResult(r.line(), r.values(), r.errors(), req.password() == null ? pw : null));
            }
            audit.record(AuditAction.TRAINERS_IMPORTED, "IMPORT", null, out.size() + " trainer(s)",
                    String.join(", ", valid.stream().map(CreateTrainerRequest::email).toList()));
            return out;
        });
    }

    @Transactional
    public ImportResult importBranches(String csv, boolean dryRun) {
        Sheet sheet = read(csv, BRANCH_COLUMNS, BRANCH_REQUIRED);
        Set<String> seen = new HashSet<>();
        List<RowResult> results = new ArrayList<>();
        List<BranchRequest> valid = new ArrayList<>();
        int line = 1;
        for (List<String> row : sheet.rows()) {
            line++;
            List<String> errors = new ArrayList<>();
            Double lat = number(sheet.get(row, "latitude"), "latitude", errors);
            Double lng = number(sheet.get(row, "longitude"), "longitude", errors);
            Double radius = number(sheet.get(row, "radius_meters"), "radius_meters", errors);
            Integer radiusInt = null;
            if (radius != null) {
                if (radius != Math.rint(radius)) {
                    errors.add("radius_meters: must be a whole number");
                } else {
                    radiusInt = radius.intValue();
                }
            }
            String code = sheet.get(row, "code").toUpperCase(Locale.ROOT);
            BranchRequest req = new BranchRequest(code, sheet.get(row, "name"), sheet.get(row, "address"), lat, lng,
                    radiusInt);
            if (errors.isEmpty()) {
                errors.addAll(violations(req).stream().map(e -> e.replace("radiusMeters", "radius_meters")).toList());
            }
            if (!code.isEmpty() && !seen.add(code)) {
                errors.add("code: appears more than once in this file");
            } else if (!code.isEmpty() && branches.existsByCodeIgnoreCase(code)) {
                errors.add("code: a branch with this code already exists");
            }
            results.add(new RowResult(line, mask(row, sheet, null), errors, null));
            if (errors.isEmpty()) {
                valid.add(req);
            }
        }
        return finish(dryRun, sheet, results, () -> {
            for (BranchRequest b : valid) {
                branches.save(new Branch(b.code(), b.name().trim(), blankToNull(b.address()), b.latitude(),
                        b.longitude(), b.radiusMeters(), QrCodes.newToken()));
            }
            audit.record(AuditAction.BRANCHES_IMPORTED, "IMPORT", null, valid.size() + " branch(es)",
                    String.join(", ", valid.stream().map(BranchRequest::code).toList()));
            return results;
        });
    }

    private ImportResult finish(boolean dryRun, Sheet sheet, List<RowResult> results,
            java.util.function.Supplier<List<RowResult>> commit) {
        int invalid = (int) results.stream().filter(r -> !r.errors().isEmpty()).count();
        int valid = results.size() - invalid;
        if (dryRun || invalid > 0) {
            return new ImportResult(dryRun, false, results.size(), valid, invalid, sheet.columns(), results);
        }
        List<RowResult> committed = commit.get();
        return new ImportResult(false, true, results.size(), valid, 0, sheet.columns(), committed);
    }

    /** Values in header order; passwords are never echoed back. */
    private static List<String> mask(List<String> row, Sheet sheet, String secretColumn) {
        Map<String, String> byCol = new HashMap<>();
        sheet.index().forEach((col, i) -> byCol.put(col, i < row.size() ? row.get(i).trim() : ""));
        Function<String, String> value = col -> col.equals(secretColumn) && !byCol.get(col).isEmpty() ? "••••••"
                : byCol.get(col);
        return sheet.columns().stream().map(value).toList();
    }

    private static Double number(String s, String col, List<String> errors) {
        if (s.isEmpty()) {
            errors.add(col + ": is required");
            return null;
        }
        try {
            double d = Double.parseDouble(s);
            if (!Double.isFinite(d)) {
                throw new NumberFormatException();
            }
            return d;
        } catch (NumberFormatException e) {
            errors.add(col + ": '" + (s.length() > 20 ? s.substring(0, 20) + "…" : s) + "' is not a number");
            return null;
        }
    }

    static String generatePassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            sb.append(PW_ALPHABET.charAt(RANDOM.nextInt(PW_ALPHABET.length())));
        }
        // Guarantee the policy's letter + digit.
        sb.append((char) ('2' + RANDOM.nextInt(8)));
        sb.insert(0, (char) ('a' + RANDOM.nextInt(26)));
        return sb.toString();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
