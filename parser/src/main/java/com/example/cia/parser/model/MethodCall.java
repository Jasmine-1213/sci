package com.example.cia.parser.model;

/**
 * 表示两个方法之间的一次有向调用。
 */
public final class MethodCall {

    private final String callerMethod;
    private final String targetMethod;
    private final CallType callType;
    private final int lineNumber;

    /**
     * 创建方法调用实例。
     *
     * @param callerMethod 调用方方法的 FQN
     * @param targetMethod 被调用方法的 FQN（若未解析到签名则为方法名）
     * @param callType 调用来源类型（源码/字节码/启发式）
     * @param lineNumber 调用发生的源码行号；未知时为 -1
     */
    public MethodCall(final String callerMethod, final String targetMethod, final CallType callType,
                      final int lineNumber) {
        this.callerMethod = callerMethod;
        this.targetMethod = targetMethod;
        this.callType = callType;
        this.lineNumber = lineNumber;
    }

    public String getCallerMethod() {
        return callerMethod;
    }

    public String getTargetMethod() {
        return targetMethod;
    }

    public CallType getCallType() {
        return callType;
    }

    public int getLineNumber() {
        return lineNumber;
    }
}
