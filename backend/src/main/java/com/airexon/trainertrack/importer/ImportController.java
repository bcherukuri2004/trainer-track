package com.airexon.trainertrack.importer;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.airexon.trainertrack.importer.ImportDtos.ImportRequest;
import com.airexon.trainertrack.importer.ImportDtos.ImportResult;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/import")
public class ImportController {

    private final ImportService imports;

    public ImportController(ImportService imports) {
        this.imports = imports;
    }

    @PostMapping("/trainers")
    public ImportResult trainers(@Valid @RequestBody ImportRequest body) {
        return imports.importTrainers(body.csv(), body.dryRun());
    }

    @PostMapping("/branches")
    public ImportResult branches(@Valid @RequestBody ImportRequest body) {
        return imports.importBranches(body.csv(), body.dryRun());
    }
}
