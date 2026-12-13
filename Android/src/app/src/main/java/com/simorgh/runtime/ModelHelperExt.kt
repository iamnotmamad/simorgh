package com.simorgh.runtime

import com.simorgh.data.Model
import com.simorgh.data.RuntimeType
import com.simorgh.runtime.aicore.AICoreModelHelper
import com.simorgh.ui.llmchat.LlmChatModelHelper

var testingModelHelper: LlmModelHelper? = null

val Model.runtimeHelper: LlmModelHelper
  get() {
    testingModelHelper?.let {
      return it
    }
    if (this.runtimeType == RuntimeType.AICORE) {
      return AICoreModelHelper
    }
    return LlmChatModelHelper
  }


