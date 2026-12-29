package com.cdy.cdy.domain.project.dto;

import com.cdy.cdy.domain.project.entity.ProjectApplicationStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class RequestDecideApplication {
    private ProjectApplicationStatus status;  // ACCEPTED | REJECTED
}
