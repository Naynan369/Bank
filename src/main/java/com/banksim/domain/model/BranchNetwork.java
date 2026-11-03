package com.banksim.domain.model;

import java.util.List;

/** A bank's service-location role, used when routing arriving visits. */
public interface BranchNetwork {
    String id();
    List<Branch> branches();
    Branch mainBranch();
    Branch nextBranch();
}
