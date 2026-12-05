package com.tuncode.springai.application.service.port.in;

import com.tuncode.springai.application.model.LawsuitSearchRequest;
import com.tuncode.springai.application.model.LawsuitSearchResult;

public interface LawsuitChatDynamicToolService {

    LawsuitSearchResult search(LawsuitSearchRequest request);
}
