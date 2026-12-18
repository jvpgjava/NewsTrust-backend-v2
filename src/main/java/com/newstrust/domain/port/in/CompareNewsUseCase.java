package com.newstrust.domain.port.in;

import com.newstrust.domain.model.NewsComparisonResult;
import com.newstrust.domain.model.NewsContentSubmission;

public interface CompareNewsUseCase {

    NewsComparisonResult compare(NewsContentSubmission left, NewsContentSubmission right);
}
