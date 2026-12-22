package com.aiot.data.service;

import com.aiot.data.dto.ParserIngressRequest;
import com.aiot.data.dto.ParserPublishResponse;

public interface DataParserService {
    ParserPublishResponse parseAndPublish(ParserIngressRequest request);
}
