package com.newstrust.domain.port.out;

import com.newstrust.domain.model.RssFeedItem;

import java.util.List;

public interface TrustedRssFeedPort {

    List<RssFeedItem> fetchRecentItems(int maxPerFeed);
}
