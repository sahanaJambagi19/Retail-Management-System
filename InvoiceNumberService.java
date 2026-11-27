package com.retailmanagement.service;

import com.retailmanagement.entity.Branch;
import com.retailmanagement.entity.InvoiceSequence;
import com.retailmanagement.repository.InvoiceSequenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/** Gap-free, unique invoice numbers per branch and year. The sequence row is locked until the checkout commits. */
@Service
@RequiredArgsConstructor
public class InvoiceNumberService {
    private final InvoiceSequenceRepository seqs;

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(Branch branch) {
        int year = LocalDate.now().getYear();
        if (!seqs.existsByBranchIdAndSeqYear(branch.getId(), year)) seqs.ensureRow(branch.getId(), year);
        InvoiceSequence s = seqs.lockFor(branch.getId(), year).orElseThrow();
        s.setLastNumber(s.getLastNumber() + 1);
        return String.format("INV-%s-%d-%06d", branch.getCode(), year, s.getLastNumber());
    }
}
