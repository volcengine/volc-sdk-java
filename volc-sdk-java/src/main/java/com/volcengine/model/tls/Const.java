package com.volcengine.model.tls;

public class Const {
    //interface-project
    public static final String CREATE_PROJECT = "/CreateProject";
    public static final String MODIFY_PROJECT = "/ModifyProject";
    public static final String DESCRIBE_PROJECT = "/DescribeProject";
    public static final String DESCRIBE_PROJECTS = "/DescribeProjects";
    public static final String DELETE_PROJECT = "/DeleteProject";

    //interface-topic
    public static final String CREATE_TOPIC = "/CreateTopic";
    public static final String MODIFY_TOPIC = "/ModifyTopic";
    public static final String DESCRIBE_TOPIC = "/DescribeTopic";
    public static final String DESCRIBE_TOPICS = "/DescribeTopics";
    public static final String DELETE_TOPIC = "/DeleteTopic";
    public static final String DESCRIBE_SHARDS = "/DescribeShards";
    public static final String DESCRIBE_LOG_CONTEXT = "/DescribeLogContext";
    public static final String WEB_TRACKS = "/WebTracks";
    public static final String DESCRIBE_HISTOGRAM = "/DescribeHistogram";
    public static final String DESCRIBE_HISTOGRAM_V1 = "/DescribeHistogramV1";


    //interface-index
    public static final String CREATE_INDEX = "/CreateIndex";
    public static final String MODIFY_INDEX = "/ModifyIndex";
    public static final String DESCRIBE_INDEX = "/DescribeIndex";
    public static final String DELETE_INDEX = "/DeleteIndex";

    //interface-processor
    public static final String CREATE_PROCESSOR = "/CreateProcessor";
    public static final String DELETE_PROCESSOR = "/DeleteProcessor";
    public static final String MODIFY_PROCESSOR = "/ModifyProcessor";
    public static final String DESCRIBE_PROCESSOR = "/DescribeProcessor";
    public static final String DESCRIBE_PROCESSORS = "/DescribeProcessors";
    public static final String EXEC_PROCESSOR = "/ExecProcessor";
    public static final String OPERATE_PROCESSOR = "/OperateProcessor";
    public static final String DESCRIBE_TOPICS_BY_PROCESSOR = "/DescribeTopicsByProcessor";
    public static final String BIND_TOPIC_PROCESSOR = "/BindTopicProcessor";
    public static final String BATCH_BIND_TOPICS = "/BatchBindTopics";
    public static final String UNBIND_TOPIC_PROCESSOR = "/UnbindTopicProcessor";
    public static final String DESCRIBE_PROCESSOR_BY_TOPIC = "/DescribeProcessorByTopic";
    public static final String DESCRIBE_PROCESSOR_BINDINGS = "/DescribeProcessorBindings";
    public static final String DESCRIBE_PROCESSOR_FUNCTIONS = "/DescribeProcessorFunctions";


    //interface-rule
    public static final String CREATE_RULE = "/CreateRule";
    public static final String MODIFY_RULE = "/ModifyRule";
    public static final String DESCRIBE_RULE = "/DescribeRule";
    public static final String DESCRIBE_RULE_V2 = "/DescribeRuleV2";
    public static final String DESCRIBE_BOUND_HOST_GROUPS = "/DescribeBoundHostGroups";
    public static final String DELETE_RULE = "/DeleteRule";
    public static final String DESCRIBE_RULES = "/DescribeRules";
    public static final String APPLY_RULE_TO_HOES_GROUPS = "/ApplyRuleToHostGroups";
    public static final String DELETE_RULE_FROM_HOST_GROUPS = "/DeleteRuleFromHostGroups";

    //interface-tag resources
    public static final String TAG_RESOURCES = "/TagResources";

    //interface-host group
    public static final String CREATE_HOST_GROUP = "/CreateHostGroup";
    public static final String MODIFY_HOST_GROUP = "/ModifyHostGroup";
    public static final String DESCRIBE_HOST_GROUP = "/DescribeHostGroup";
    public static final String DESCRIBE_HOST_GROUP_V2 = "/DescribeHostGroupV2";
    public static final String DELETE_HOST_GROUP = "/DeleteHostGroup";
    public static final String DESCRIBE_HOST_GROUPS = "/DescribeHostGroups";
    public static final String DESCRIBE_HOST_GROUPS_V2 = "/DescribeHostGroupsV2";
    public static final String DESCRIBE_HOSTS = "/DescribeHosts";
    public static final String DELETE_HOST = "/DeleteHost";
    public static final String DESCRIBE_HOST_GROUP_RULES = "/DescribeHostGroupRules";
    public static final String MODIFY_HOST_GROUPS_AUTO_UPDATE = "/ModifyHostGroupsAutoUpdate";
    public static final String DELETE_ABNORMAL_HOSTS = "/DeleteAbnormalHosts";

    //interface-logs
    public static final String PUT_LOGS = "/PutLogs";
    public static final String DESCRIBE_CURSOR = "/DescribeCursor";
    public static final String DESCRIBE_CURSOR_TIME = "/DescribeCursorTime";
    public static final String CONSUME_LOGS = "/ConsumeLogs";
    public static final String CONSUME_ORIGIN_LOGS = "/ConsumeOriginalLogs";
    public static final String TLS_ORIGINAL_HEADER = "x-tls-original";
    public static final String ANONYMOUS_IDENTITY_HEADER = "x-tls-anonymous-identity";
    public static final String SEARCH_LOGS = "/SearchLogs";
    public static final String MANUAL_SHARD_SPLIT = "/ManualShardSplit";
    public static final String MANUAL_MERGE_SHARD = "/ManualMergeShard";
    //alarm and group
    public static final String CREATE_ALARM = "/CreateAlarm";
    public static final String MODIFY_ALARM = "/ModifyAlarm";
    public static final String DELETE_ALARM = "/DeleteAlarm";
    public static final String DESCRIBE_ALARMS = "/DescribeAlarms";
    public static final String CREATE_ALARM_NOTIFY_GROUP = "/CreateAlarmNotifyGroup";
    public static final String MODIFY_ALARM_NOTIFY_GROUP = "/ModifyAlarmNotifyGroup";
    public static final String DELETE_ALARM_NOTIFY_GROUP = "/DeleteAlarmNotifyGroup";
    public static final String DELETE_ALARM_WEBHOOK_INTEGRATION = "/DeleteAlarmWebhookIntegration";
    public static final String DESCRIBE_ALARM_NOTIFY_GROUPS = "/DescribeAlarmNotifyGroups";
    public static final String CREATE_ALARM_WEBHOOK_INTEGRATION = "/CreateAlarmWebhookIntegration";
    public static final String DELETE_ALARM_CONTENT_TEMPLATE = "/DeleteAlarmContentTemplate";
    public static final String DESCRIBE_ALARM_CONTENT_TEMPLATES = "/DescribeAlarmContentTemplates";
    public static final String DESCRIBE_ALARM_WEBHOOK_INTEGRATIONS = "/DescribeAlarmWebhookIntegrations";
    public static final String MODIFY_ALARM_WEBHOOK_INTEGRATION = "/ModifyAlarmWebhookIntegration";

    // kafka consumer
    public static final String OPEN_KAFKA_CONSUMER = "/OpenKafkaConsumer";
    public static final String CLOSE_KAFKA_CONSUMER = "/CloseKafkaConsumer";
    public static final String DESCRIBE_KAFKA_CONSUMER = "/DescribeKafkaConsumer";

    // download task
    public static final String CREATE_DOWNLOAD_TASK = "/CreateDownloadTask";
    public static final String CANCEL_DOWNLOAD_TASK = "/CancelDownloadTask";
    public static final String DESCRIBE_DOWNLOAD_TASKS = "/DescribeDownloadTasks";
    public static final String DESCRIBE_DOWNLOAD_URL = "/DescribeDownloadUrl";

    // log backflow task
    public static final String CREATE_LOG_BACK_FLOW_TASK = "/CreateLogBackFlowTask";
    public static final String DELETE_LOG_BACK_FLOW_TASK = "/DeleteLogBackFlowTask";
    public static final String DESCRIBE_LOG_BACK_FLOW_TASKS = "/DescribeLogBackFlowTasks";
    public static final String MODIFY_LOG_BACK_FLOW_TASK = "/ModifyLogBackFlowTask";

    // import task
    public static final String CREATE_IMPORT_TASK = "/CreateImportTask";
    public static final String DESCRIBE_IMPORT_TASKS = "/DescribeImportTasks";
    public static final String MODIFY_IMPORT_TASK = "/ModifyImportTask";
    public static final String DELETE_IMPORT_TASK = "/DeleteImportTask";
    public static final String DESCRIBE_IMPORT_TASK = "/DescribeImportTask";

    public static final String CREATE_CONSUMER_GROUP = "/CreateConsumerGroup";
    public static final String DELETE_CONSUMER_GROUP = "/DeleteConsumerGroup";
    public static final String MODIFY_CONSUMER_GROUP = "/ModifyConsumerGroup";
    public static final String DESCRIBE_CONSUMER_GROUPS = "/DescribeConsumerGroups";
    public static final String CONSUMER_HEARTBEAT = "/ConsumerHeartbeat";
    public static final String DESCRIBE_CHECKPOINT = "/DescribeCheckPoint";
    public static final String MODIFY_CHECKPOINT = "/ModifyCheckPoint";
    public static final String RESET_CHECKPOINT = "/ResetCheckPoint";
    public static final String GET_ACCOUNT_STATUS = "/GetAccountStatus";

    // trace instance
    public static final String TRACE_INSTANCE_ID = "TraceInstanceId";
    public static final String MODIFY_TRACE_INSTANCE = "/ModifyTraceInstance";
    public static final String DELETE_TRACE_INSTANCE = "/DeleteTraceInstance";
    public static final String CREATE_TRACE_INSTANCE = "/CreateTraceInstance";
    public static final String DESCRIBE_TRACE_INSTANCE = "/DescribeTraceInstance";
    public static final String DESCRIBE_TRACE_INSTANCES = "/DescribeTraceInstances";
    public static final String DESCRIBE_TRACE = "/DescribeTrace";
    public static final String SEARCH_TRACES = "/SearchTraces";

    public static final String ACTIVE_TLS_ACCOUNT = "/ActiveTlsAccount";

    public static final String TLS = "TLS";
    public static final int CONNECTION_TIMEOUT_MS = 60000;
    public static final int SOCKET_TIMEOUT_MS = 60000;

    public static final String REGION = "Region";
    public static final String X_TLS_REQUESTID = "X-Tls-Requestid";
    public static final String PROJECTS_LIST_KEY = "Projects";
    public static final String TOPICS_LIST_KEY = "Topics";
    public static final String TOTAL = "Total";
    public static final String IMPORT_CONFIG = "ImportConfig";
    public static final String IMPORT_TYPE = "ImportType";
    public static final String SOURCE_CONFIG = "SourceConfig";
    public static final String DESTINATION_CONFIG = "DestinationConfig";
    public static final String PROGRESS = "Progress";
    public static final String IMPORTED_LOG_COUNT = "ImportedLogCount";
    public static final String TOTAL_LOG_COUNT = "TotalLogCount";
    public static final String PERCENTAGE = "Percentage";


    //projectInfo
    public static final String PROJECT_ID = "ProjectId";
    public static final String IS_FULL_NAME = "IsFullName";
    public static final String PAGE_NUMBER = "PageNumber";
    public static final String PAGE_SIZE = "PageSize";
    public static final String ORDER_FIELD = "OrderField";
    public static final String PROJECT_NAME = "ProjectName";
    public static final String DESCRIPTION = "Description";
    public static final String CREATE_TIME = "CreateTime";
    public static final String TOPIC_CNT = "TopicCount";
    public static final String INNER_NET_DOMIN = "InnerNetDomain";
    public static final String EMPTY_JSON = "{}";
    public static final String TOTAL_KEY = "Total";
    public static final String PROJECT_TAGS = "Tags";

    //topicInfo
    public static final String TOPIC_NAME = "TopicName";
    public static final String TOPIC_ID = "TopicId";
    public static final String TTL = "Ttl";
    public static final String SHARD_COUNT = "ShardCount";
    public static final String AUTO_SPLIT = "AutoSplit";
    public static final String MAX_SPLIT_SHARD = "MaxSplitShard";
    public static final String MAX_SPLIT_PARTITIONS = "MaxSplitPartitions";
    public static final String ENABLE_TRACKING = "EnableTracking";
    public static final String BACKEND_CONFIG = "BackendConfig";
    public static final String TAGS = "Tags";
    public static final String LOG_PUBLIC_IP = "LogPublicIP";
    public static final String ENABLE_HOT_TTL = "EnableHotTtl";
    public static final String HOT_TTL = "HotTtl";
    public static final String COLD_TTL = "ColdTtl";
    public static final String ARCHIVE_TTL = "ArchiveTtl";
    public static final String KMS_ENCRYPT_CONF = "EncryptConf";
    public static final String KMS_ENABLE = "enable";
    public static final String KMS_ENCRYPT_TYPE = "encrypt_type";
    public static final String KMS_ENCRYPT_USER_CMK_CONF = "user_cmk_info";
    public static final String KMS_ENCRYPT_USER_CMK_CONF_USER_CMK_ID = "user_cmk_id";
    public static final String KMS_ENCRYPT_USER_CMK_CONF_TRN = "trn";
    public static final String KMS_ENCRYPT_USER_CMK_CONF_REGION_ID = "region_id";
    public static final String KMS_ENCRYPT_USER_CMK_CONF_FROM_TLS = "from_tls";
    public static final String METERING_MODE = "MeteringMode";
    public static final String TLS_VERSION = "TLSVersion";
    public static final String BIND_PROCESSOR = "BindProcessor";
    public static final String PROCESSOR_ID = "ProcessorID";
    public static final String PROCESSOR_ID_HUMP = "ProcessorId";
    public static final String PROCESSOR_NAME = "ProcessorName";
    public static final String PROCESSOR_TYPE = "ProcessorType";
    public static final String PROCESSOR_DSL_TYPE = "ProcessorDSLType";
    public static final String PROCESSOR_STATUS = "ProcessorStatus";
    public static final String DSL_CONTENT = "DSLContent";
    public static final String FAIL_STRATEGY = "FailStrategy";
    public static final String TIMEOUT_MS = "TimeoutMs";
    public static final String MAX_QPS = "MaxQps";
    public static final String EXEC_ACTION = "ExecAction";
    public static final String EXEC_STATUS = "ExecStatus";
    public static final String OPERATE_ACTION = "OperateAction";
    public static final String PROCESSED_LOG = "ProcessedLog";
    public static final String TOPIC_IDS = "TopicIds";
    public static final String ITEMS = "Items";
    public static final String FUNCTIONS = "Functions";
    public static final String FUZZY_SEARCH_KEY = "FuzzySearchKey";
    public static final String ORDER_BY_PROJECT = "OrderByProject";
    public static final String REGIONS = "Regions";

    //shard
    public static final String SHARDS = "Shards";
    public static final String SHARD_ID = "ShardId";
    public static final String INCLUSIVE_BEGIN_KEY = "InclusiveBeginKey";
    public static final String EXCLUSIVE_END_KEY = "ExclusiveEndKey";
    public static final String STOP_WRITE_TIME = "StopWriteTime";

    //indexInfo
    public static final String FULL_TEXT = "FullText";
    public static final String KEY_VALUE = "KeyValue";
    public static final String VALUE_TYPE = "ValueType";
    public static final String KEY = "Key";
    public static final String VALUE = "Value";
    public static final String DELIMITER = "Delimiter";
    public static final String CASE_SENSITIVE = "CaseSensitive";
    public static final String INCLUDE_CHINESE = "IncludeChinese";
    public static final String SQL_FLAG = "SqlFlag";
    public static final String MODIFY_TIME = "ModifyTime";
    public static final String JSON_KEYS = "JsonKeys";
    public static final String INDEX_ALL = "IndexAll";
    public static final String USER_INNER_KEY_VALUE = "UserInnerKeyValue";
    public static final String LOG_REDUCE = "LogReduce";
    public static final String LOG_REDUCE_BLACK_LIST = "LogReduceBlackList";
    public static final String LOG_REDUCE_WHITE_LIST = "LogReduceWhiteList";
    public static final String ALLOW_EDIT = "AllowEdit";
    public static final String ALLOW_DELETE = "AllowDelete";

    // Tags
    public static final String LIST_TAGS_FOR_RESOURCES = "/ListTagsForResources";
    public static final String ADD_TAGS_TO_RESOURCE = "/AddTagsToResource";
    public static final String UNTAG_RESOURCES = "/UntagResources";
    public static final String REMOVE_TAGS_FROM_RESOURCE = "/RemoveTagsFromResource";
    public static final String RESOURCE_TYPE = "ResourceType";
    public static final String RESOURCES_LIST = "ResourcesList";
    public static final String RESOURCE_ID = "ResourceId";
    public static final String TAG_KEYS = "TagKeyList";

    public static final String MAX_TEXT_LEN = "MaxTextLen";
    public static final String ENABLE_AUTO_INDEX = "EnableAutoIndex";
    public static final String ENABLE_PHRASE_INDEX = "EnablePhraseIndex";

    // ruleInfo
    public static final String RULE_ID = "RuleId";
    public static final String RULE_INFO = "RuleInfo";
    public static final String RULE_INFOS = "RuleInfos";
    public static final String RULE_NAME = "RuleName";
    public static final String PATHS = "Paths";
    public static final String LOG_TYPE = "LogType";
    public static final String EXTRACT_RULE = "ExtractRule";
    public static final String EXCLUDE_PATHS = "ExcludePaths";
    public static final String USER_DEFINE_RULE = "UserDefineRule";
    public static final String LOG_SAMPLE = "LogSample";
    public static final String INPUT_TYPE = "InputType";
    public static final String TYPE = "Type";
    public static final String CONTAINER_RULE = "ContainerRule";
    public static final String KEYS = "Keys";
    public static final String TIME_KEY = "TimeKey";
    public static final String TIME_FORMAT = "TimeFormat";
    public static final String SKIP_LINE_COUNT = "SkipLineCount";
    public static final String TIME_SAMPLE = "TimeSample";
    public static final String FILTER_KEY_REGEX = "FilterKeyRegex";
    public static final String REGEX = "Regex";
    public static final String UN_MATCH_UP_LOAD_SWITCH = "UnMatchUpLoadSwitch";
    public static final String UN_MATCH_LOG_KEY = "UnMatchLogKey";
    public static final String CONTAINER_NAME_REGEX = "ContainerNameRegex";
    public static final String INCLUDE_CONTAINER_LABEL_REGEX = "IncludeContainerLabelRegex";
    public static final String EXCLUDE_CONTAINER_LABEL_REGEX = "ExcludeContainerLabelRegex";
    public static final String INCLUDE_CONTAINER_ENV_REGEX = "IncludeContainerEnvRegex";
    public static final String EXCLUDE_CONTAINER_ENV_REGEX = "ExcludeContainerEnvRegex";

    // TagResources constants
    public static final String RESOURCE_LIST = "ResourcesIds";
    public static final String KUBERNETES_RULE = "KubernetesRule";
    public static final String NAMESPACE_NAME_REGEX = "NamespaceNameRegex";
    public static final String WORKLOAD_TYPE = "WorkloadType";
    public static final String WORKLOAD_NAME_REGEX = "WorkloadNameRegex";
    public static final String INCLUDE_POD_LABEL_REGEX = "IncludePodLabelRegex";
    public static final String EXCLUDE_POD_LABEL_REGEX = "ExcludePodLabelRegex";
    public static final String POD_NAME_REGEX = "PodNameRegex";
    public static final String LABEL_TAG = "LabelTag";
    public static final String ANNOTATION_TAG = "AnnotationTag";
    public static final String ENV_TAG = "EnvTag";
    public static final String QUOTE = "Quote";
    public static final String BEGIN_REGEX = "BeginRegex";
    public static final String LOG_REGEX = "LogRegex";
    public static final String PARSE_PATH_RULE = "ParsePathRule";
    public static final String PATH_SAMPLE = "PathSample";
    public static final String STREAM = "Stream";
    public static final String HASH_KEY = "HashKey";
    public static final String FORMAT = "Format";
    public static final String SHARD_HASH_KEY = "ShardHashKey";
    public static final String ENABLE_RAW_LOG = "EnableRawLog";
    public static final String FIELDS = "Fields";
    public static final String LOG_TEMPLATE = "LogTemplate";
    public static final String PLUGIN = "Plugin";
    public static final String PROCESSORS = "processors";
    public static final String ADVANCED = "Advanced";
    public static final String TAIL_FILES = "TailFiles";
    public static final String CLOSE_INACTIVE = "CloseInactive";
    public static final String CLOSE_REMOVED = "CloseRemoved";
    public static final String CLOSE_RENAMED = "CloseRenamed";
    public static final String CLOSE_EOF = "CloseEOF";
    public static final String CLOSE_TIMEOUT = "CloseTimeout";
    public static final String PAUSE = "Pause";


    //hostGroupInfo
    public static final String HOST_GROUP_INFOS = "HostGroupInfos";
    public static final String HOST_GROUP_INFO = "HostGroupInfo";
    public static final String HOST_GROUP_ID = "HostGroupId";
    public static final String HOST_GROUP_IDS = "HostGroupIds";
    public static final String HOST_GROUP_NAME = "HostGroupName";
    public static final String HOST_GROUP_TYPE = "HostGroupType";
    public static final String HOST_IP_LIST = "HostIpList";
    public static final String HOST_COUNT = "HostCount";
    public static final String HOST_IDENTIFIER = "HostIdentifier";
    public static final String NORMAL_HEARTBEAT_STATUS_COUNT = "NormalHeartbeatStatusCount";
    public static final String ABNORMAL_HEARTBEAT_STATUS_COUNT = "AbnormalHeartbeatStatusCount";
    public static final String RULE_COUNT = "RuleCount";
    public static final String HOST_GROUP_HOST_RULES_INFO = "HostGroupHostsRulesInfo";
    public static final String HOST_GROUP_HOSTS_RULES_INFOS = "HostGroupHostsRulesInfos";
    public static final String HOST_INFOS = "HostInfos";
    public static final String IP = "Ip";
    public static final String LOG_COLLECTOR_VERSION = "LogCollectorVersion";
    public static final String HEARTBEAT_STATUS = "HeartbeatStatus";
    public static final String AUTO_UPDATE = "AutoUpdate";
    public static final String HIDDEN = "Hidden";
    public static final String UPDATE_START_TIME = "UpdateStartTime";
    public static final String UPDATE_END_TIME = "UpdateEndTime";
    public static final String SERVICE_LOGGING = "ServiceLogging";
    public static final String AGENT_LATEST_VERSION = "AgentLatestVersion";
    public static final String TIME_ZONE = "TimeZone";
    public static final String TIME_EXTRACT_REGEX = "TimeExtractRegex";
    public static final String ENABLE_NANOSECOND = "EnableNanosecond";
    public static final String EXCLUDE_POD_ANNOTATION_REGEX = "ExcludePodAnnotationRegex";
    public static final String INCLUDE_POD_ANNOTATION_REGEX = "IncludePodAnnotationRegex";
    public static final String ENABLE_ALL_LABEL_TAG = "EnableAllLabelTag";
    public static final String NO_LINE_TERMINATOR_EOF_MAX_TIME = "NoLineTerminatorEOFMaxTime";
    public static final String RAW_LOG_KEY = "RawLogKey";
    public static final String HOSTNAME_KEY = "HostnameKey";
    public static final String ENABLE_HOSTNAME = "EnableHostname";
    public static final String HOST_GROUP_LABEL_KEY = "HostGroupLabelKey";
    public static final String ENABLE_HOST_GROUP_LABEL = "EnableHostGroupLabel";
    public static final String TAIL_SIZE_KB = "TailSizeKb";
    public static final String IGNORE_OLDER = "IgnoreOlder";
    public static final String MULTI_COLLECTS_TYPE = "MultiCollectsType";

    //alarmNotifyGroup
    public static final String ALARM_ID = "AlarmId";
    public static final String ALARM_DISABLED = "AlarmDisabled";
    public static final String ALARM_NAME = "AlarmName";
    public static final String STATUS = "Status";
    public static final String QUERY_REQUEST = "QueryRequest";
    public static final String REQUEST_CYCLE = "RequestCycle";
    public static final String CONDITION = "Condition";
    public static final String TRIGGER_PERIOD = "TriggerPeriod";
    public static final String ALARM_NOTIFY_GROUP = "AlarmNotifyGroup";
    public static final String USER_DEFINE_MSG = "UserDefineMsg";
    public static final String SEVERITY = "Severity";
    public static final String ALARM_NOTIFY_GROUP_ID = "AlarmNotifyGroupId";
    public static final String ALARM_NOTIFY_GROUP_NAME = "AlarmNotifyGroupName";
    public static final String NOTIFY_TYPE = "NotifyType";
    public static final String RECEIVERS = "Receivers";
    public static final String RECEIVER_TYPE = "ReceiverType";
    public static final String RECEIVER_NAMES = "ReceiverNames";
    public static final String RECEIVER_NAME = "ReceiverName";
    public static final String RECEIVER_CHANNELS = "ReceiverChannels";
    public static final String START_TIME = "StartTime";
    public static final String END_TIME = "EndTime";
    public static final String IAM_PROJECT_NAME = "IamProjectName";
    public static final String CS_ACCOUNT_CHANNEL = "CsAccountChannel";
    public static final String QUERY = "Query";
    public static final String NUMBER = "Number";
    public static final String START_TIME_OFFSET = "StartTimeOffset";
    public static final String END_TIME_OFFSET = "EndTimeOffset";
    public static final String TIME_SPAN_TYPE = "TimeSpanType";
    public static final String TRUNCATED_TIME = "TruncatedTime";
    public static final String TIME = "Time";
    public static final String ALARM_NOTIFY_GROUPS = "AlarmNotifyGroups";
    public static final String ALARM_PERIOD = "AlarmPeriod";
    public static final String ALARMS = "Alarms";
    public static final String ALARM_PERIOD_DETAIL = "AlarmPeriodDetail";
    public static final String ALARM_CONTENT_TEMPLATES = "AlarmContentTemplates";
    public static final String ALARM_CONTENT_TEMPLATE_ID = "AlarmContentTemplateId";
    public static final String ALARM_CONTENT_TEMPLATE_NAME = "AlarmContentTemplateName";
    public static final String CONTENT = "Content";
    public static final String SMS_CONTENT = "SmsContent";
    public static final String VMS_CONTENT = "VmsContent";
    public static final String EMAIL_CONTENT = "EmailContent";
    public static final String WEBHOOK_CONTENT = "WebhookContent";
    public static final String DING_TALK_CONTENT = "DingTalkContent";
    public static final String LARK_CONTENT = "LarkContent";
    public static final String WE_CHAT_CONTENT = "WeChatContent";
    public static final String JOIN_CONFIGURATIONS = "JoinConfigurations";
    public static final String TRIGGER_CONDITIONS = "TriggerConditions";
    public static final String SEND_RESOLVED = "SendResolved";
    public static final String END_TIME_OFFSET_UNIT = "EndTimeOffsetUnit";
    public static final String START_TIME_OFFSET_UNIT = "StartTimeOffsetUnit";
    public static final String GENERAL_WEBHOOK_URL = "GeneralWebhookUrl";
    public static final String NOTICE_RULES = "NoticeRules";
    public static final String GENERAL_WEBHOOK_BODY = "GeneralWebhookBody";
    public static final String ALARM_WEBHOOK_AT_USERS = "AlarmWebhookAtUsers";
    public static final String ALARM_WEBHOOK_IS_AT_ALL = "AlarmWebhookIsAtAll";
    public static final String ALARM_WEBHOOK_AT_GROUPS = "AlarmWebhookAtGroups";
    public static final String GENERAL_WEBHOOK_METHOD = "GeneralWebhookMethod";
    public static final String GENERAL_WEBHOOK_HEADERS = "GeneralWebhookHeaders";
    public static final String ALARM_WEBHOOK_INTEGRATION_NAME = "AlarmWebhookIntegrationName";
    public static final String HAS_NEXT = "HasNext";
    public static final String RULE_NODE = "RuleNode";
    public static final String HAS_END_NODE = "HasEndNode";
    public static final String RECEIVER_INFOS = "ReceiverInfos";
    public static final String CHILDREN = "Children";
    public static final String COUNT_CONDITION = "CountCondition";
    public static final String NO_DATA = "NoData";
    public static final String SET_OPERATION_TYPE = "SetOperationType";
    public static final String SMS = "SMS";
    public static final String PHONE = "Phone";
    public static final String EMAIL = "Email";
    public static final String GENERAL_WEBHOOK = "GeneralWebhook";
    public static final String X_TLS_HASHKEY = "x-tls-hashkey";
    public static final String X_TLS_COMPRESS_TYPE = "x-tls-compresstype";
    public static final String X_TLS_BODY_RAW_SIZE = "x-tls-bodyrawsize";
    public static final String Log_Count_Header = "log-count";
    public static final String Earliest_Log_Time_Header = "earliest-log-time";
    public static final String Latest_Log_Time_Header = "latest-log-time";
    public static final String WEBHOOK = "Webhook";
    public static final String WEBHOOK_NAME = "WebhookName";
    public static final String WEBHOOK_TYPE = "WebhookType";
    public static final String WEBHOOK_URL = "WebhookUrl";
    public static final String WEBHOOK_METHOD = "WebhookMethod";
    public static final String WEBHOOK_SECRET = "WebhookSecret";
    public static final String WEBHOOK_HEADERS = "WebhookHeaders";
    public static final String ALARM_WEBHOOK_INTEGRATION_ID = "AlarmWebhookIntegrationId";
    public static final String WEBHOOK_ID = "WebhookID";
    public static final String CONSUME_TOPIC = "ConsumeTopic";
    public static final String INTERVAL = "Interval";
    public static final String TOTAL_COUNT = "TotalCount";
    public static final String HISTOGRAM = "Histogram";
    public static final String ALLOW_CONSUME = "AllowConsume";

    //log
    public static final String CURSOR = "Cursor";
    public static final String END_CURSOR = "EndCursor";
    public static final String FROM = "From";
    public static final String LOG_GROUP_COUNT = "LogGroupCount";
    public static final String COMPRESSION = "Compression";
    public static final String X_TLS_CURSOR = "X-Tls-Cursor";
    public static final String X_TLS_COUNT = "X-Tls-Count";
    public static final String OFFSET = "Offset";
    public static final String CONTEXT = "Context";
    public static final String SORT = "Sort";
    public static final String RESULT_STATUS = "ResultStatus";
    public static final String HIT_COUNT = "HitCount";
    public static final String LIST_OVER = "ListOver";
    public static final String ANALYSIS = "Analysis";
    public static final String COUNT = "Count";
    public static final String LOGS = "Logs";
    public static final String ANALYSIS_RESULT = "AnalysisResult";
    public static final String SCHEMA = "Schema";
    public static final String DATA = "Data";
    public static final String HIGH_LIGHT = "HighLight";
    public static final String ACCURATE_QUERY = "AccurateQuery";
    public static final String MUST_COMPLETE = "MustComplete";
    public static final String ELAPSED_MILLISECOND = "ElapsedMillisecond";
    public static final String LZ4 = "lz4";
    public static final String ZLIB = "zlib";
    public static final String MD5 = "MD5";
    public static final String HEADER_CONTENT_MD5 = "Content-MD5";
    public static final String SOURCE = "Source";
    public static final String PREV_OVER = "PrevOver";
    public static final String NEXT_OVER = "NextOver";
    public static final String LOG_CONTEXT_INFOS = "LogContextInfos";
    public static final String CONTEXT_FLOW = "ContextFlow";
    public static final String PACKAGE_OFFSET = "PackageOffset";
    public static final String PREV_LOGS = "PrevLogs";
    public static final String NEXT_LOGS = "NextLogs";
    public static final String REGION_TOPICS = "RegionTopics";

    //download task
    public static final String TASK_ID = "TaskId";
    public static final String TASK_NAME = "TaskName";
    public static final String DATA_FORMAT = "DataFormat";
    public static final String TASK_STATUS = "TaskStatus";
    public static final String LOG_SIZE = "LogSize";
    public static final String LOG_COUNT = "LogCount";
    public static final String DOWNLOAD_URL = "DownloadUrl";
    public static final String TASKS = "Tasks";
    public static final String ALLOW_INCOMPLETE = "AllowIncomplete";
    public static final String CURSOR_TIME = "CursorTime";
    public static final String BACK_FLOW_END_TIME = "BackFlowEndTime";
    public static final String BACK_FLOW_START_TIME = "BackFlowStartTime";
    public static final String LOG_BACK_FLOW_TASK_SOURCE = "LogBackFlowTaskSource";
    public static final String LOG_BACK_FLOW_TASK_TOPIC_SOURCE = "LogBackFlowTaskTopicSource";
    public static final String ETL_TASK_INFO = "ETLTaskInfo";
    public static final String ETL_TASK_ID = "ETLTaskId";
    public static final String ETL_TASK_NAME = "ETLTaskName";
    public static final String QUERY_PARAMS = "QueryParams";
    public static final String SCHEDULE_SQL_TASK_INFO = "ScheduleSqlTaskInfo";
    public static final String SHIPPER_TO_TOS_INFO = "ShipperToTosInfo";
    public static final String SHIPPER_TO_AGENT_LOOP_INFO = "ShipperToAgentLoopInfo";
    public static final String LOG_BACK_FLOW_TASKS = "LogBackFlowTasks";
    public static final String RELA_TASKS_INFO = "RelaTasksInfo";
    public static final String SCHEDULE_SQL_TASK_NAME = "ScheduleSQLTaskName";
    public static final String MAX_RETRY_TIMES = "MaxRetryTimes";
    public static final String MAX_TIMEOUT = "MaxTimeout";
    public static final String ASC = "Asc";
    public static final String LIMIT = "Limit";
    public static final String ORDER = "Order";
    public static final String COLUMN = "Column";
    public static final String FILTERS = "Filters";
    public static final String FIELD = "Field";
    public static final String VALUES = "Values";
    public static final String OPERATOR = "Operator";
    public static final String LOG_BACK_FLOW_STATUS_DONE = "DONE";
    public static final String LOG_BACK_FLOW_STATUS_CREATING = "CREATING";
    public static final String LOG_BACK_FLOW_STATUS_FINISHED = "FINISHED";
    public static final String LOG_BACK_FLOW_STATUS_DELETING = "DELETING";
    public static final String LOG_BACK_FLOW_STATUS_CREATE_FAILED = "CREATEFAILED";
    public static final String LOG_BACK_FLOW_STATUS_RUN_FAILED = "RUNFAILED";

    // 消费组消费
    public static final String PROJECT_ID_UPPERCASE = "ProjectID";
    public static final String TOPIC_ID_UPPERCASE = "TopicID";
    public static final String SHARD_ID_UPPERCASE = "ShardID";
    public static final String TOPIC_ID_LIST = "TopicIDList";
    public static final String CONSUMER_GROUP_NAME = "ConsumerGroupName";
    public static final String POSITION = "Position";
    public static final String CONSUMER_NAME = "ConsumerName";
    public static final String HEARTBEAT_TTL = "HeartbeatTTL";
    public static final String ORDERED_CONSUME = "OrderedConsume";
    public static final String CONSUMER = "Consumer";
    public static final String SHARD_IDS = "ShardIDs";
    public static final String CONSUMER_GROUPS = "ConsumerGroups";
    public static final String CHECKPOINT = "Checkpoint";
    public static final String UPDATE_TIME = "UpdateTime";
    public static final String CONSUME_FROM = "ConsumeFrom";
    public static final String HEARTBEAT_INTERVAL_IN_SECOND = "HeartbeatIntervalInSecond";
    public static final String DATA_FETCH_INTERVAL_IN_MILLISECOND = "DataFetchIntervalInMillisecond";
    public static final String FLUSH_CHECKPOINT_INTERVAL_IN_SECOND = "FlushCheckpointIntervalInSecond";

    // 公用常量
    public static final String ERROR_CODE = "ErrorCode";
    public static final String ERROR_MESSAGE = "ErrorMessage";
    public static final String INVALID_ARGUMENT = "InvalidArgument";
    public static final String ERROR_CONSUMER_GROUP_ALREADY_EXISTS = "ConsumerGroupAlreadyExists";
    public static final String ERROR_CONSUMER_HEARTBEAT_EXPIRED = "ConsumerHeartbeatExpired";
    public static final int HTTP_STATUS_OK = 200;
    public static final String TOPIC = "Topic";
    public static final String DATE_FORMAT = "yyyyMMdd";
    public static final String SEPARATOR = "-";
    public static final String HEADER_API_VERSION = "x-tls-apiversion";
    public static final String API_VERSION_V_0_3_0 = "0.3.0";
    public static final String API_VERSION_V_0_2_0 = "0.2.0";

    // import task
    public static final String SOURCE_TYPE = "SourceType";
    public static final String IMPORT_SOURCE_INFO = "ImportSourceInfo";
    public static final String TARGET_INFO = "TargetInfo";
    public static final String TOS_SOURCE_INFO = "TosSourceInfo";
    public static final String KAFKA_SOURCE_INFO = "KafkaSourceInfo";
    public static final String BUCKET = "bucket";
    public static final String PREFIX = "prefix";
    public static final String COMPRESS_TYPE = "compress_type";
    public static final String HOST = "host";
    public static final String GROUP = "group";
    public static final String KAFKA_TOPIC = "topic";
    public static final String ENCODE = "encode";
    public static final String PASSWORD = "password";
    public static final String PROTOCOL = "protocol";
    public static final String USERNAME = "username";
    public static final String MECHANISM = "mechanism";
    public static final String INSTANCE_ID = "instance_id";
    public static final String IS_NEED_AUTH = "is_need_auth";
    public static final String INITIAL_OFFSET = "initial_offset";
    public static final String TIME_SOURCE_DEFAULT = "time_source_default";

    // ETL Task constants
    public static final String DESCRIBE_ETL_TASK = "/DescribeETLTask";
    public static final String DELETE_ETL_TASK = "/DeleteETLTask";
    public static final String MODIFY_ETL_TASK = "/ModifyETLTask";
    public static final String MODIFY_ETL_TASK_STATUS = "/ModifyETLTaskStatus";
    public static final String DESCRIBE_ETL_TASKS = "/DescribeETLTasks";
    public static final String CREATE_ETL_TASK = "/CreateETLTask";
    public static final String MAX_FETCH_LOG_GROUP_COUNT = "MaxFetchLogGroupCount";
    public static final String STOP_TIMEOUT = "StopTimeout";
    public static final String DSL_TYPE = "DSLType";
    public static final String ENABLE = "Enable";
    public static final String FROM_TIME = "FromTime";
    public static final String LAST_ENABLE_TIME = "LastEnableTime";
    public static final String NAME = "Name";
    public static final String SCRIPT = "Script";
    public static final String SOURCE_TOPIC_ID = "SourceTopicId";
    public static final String SOURCE_TOPIC_NAME = "SourceTopicName";
    public static final String TARGET_RESOURCES = "TargetResources";
    public static final String TASK_TYPE = "TaskType";
    public static final String TO_TIME = "ToTime";
    public static final String ALIAS = "Alias";
    public static final String ROLE_TRN = "RoleTrn";
    public static final String ETL_STATUS = "ETLStatus";

    // shipper interface
    public static final String CREATE_SHIPPER = "/CreateShipper";
    public static final String DESCRIBE_SHIPPERS = "/DescribeShippers";
    public static final String DELETE_SHIPPER = "/DeleteShipper";
    public static final String MODIFY_SHIPPER = "/ModifyShipper";
    public static final String DESCRIBE_SHIPPER = "/DescribeShipper";

    // shipper constants
    public static final String SHIPPERS = "Shippers";
    public static final String SHIPPER_ID = "ShipperId";
    public static final String SHIPPER_NAME = "ShipperName";
    public static final String SHIPPER_TYPE = "ShipperType";
    public static final String SHIPPER_START_TIME = "ShipperStartTime";
    public static final String SHIPPER_END_TIME = "ShipperEndTime";
    public static final String CONTENT_INFO = "ContentInfo";
    public static final String DASHBOARD_ID = "DashboardId";
    public static final String TOS_SHIPPER_INFO = "TosShipperInfo";
    public static final String KAFKA_SHIPPER_INFO = "KafkaShipperInfo";
    public static final String SHIPPER_BUCKET = "Bucket";
    public static final String SHIPPER_PREFIX = "Prefix";
    public static final String SHIPPER_MAX_SIZE = "MaxSize";
    public static final String SHIPPER_COMPRESS = "Compress";
    public static final String SHIPPER_INTERVAL = "Interval";
    public static final String SHIPPER_PARTITION_FORMAT = "PartitionFormat";
    public static final String KAFKA_INSTANCE = "Instance";
    public static final String KAFKA_TOPIC_NAME = "KafkaTopic";

    public static final String CSV_INFO = "CsvInfo";
    public static final String JSON_INFO = "JsonInfo";
    public static final String PRINT_HEADER = "PrintHeader";
    public static final String NON_FIELD_CONTENT = "NonFieldContent";
    public static final String ESCAPE_CHAR = "EscapeChar";
    public static final String ESCAPE = "Escape";


    // Schedule SQL Task
    public static final String CREATE_SCHEDULE_SQL_TASK = "/CreateScheduleSqlTask";
    public static final String DELETE_SCHEDULE_SQL_TASK = "/DeleteScheduleSqlTask";
    public static final String DESCRIBE_SCHEDULE_SQL_TASK = "/DescribeScheduleSqlTask";
    public static final String DESCRIBE_SCHEDULE_SQL_TASKS = "/DescribeScheduleSqlTasks";
    public static final String MODIFY_SCHEDULE_SQL_TASK = "/ModifyScheduleSqlTask";
    public static final String DEST_REGION = "DestRegion";
    public static final String DEST_TOPIC_ID = "DestTopicID";
    public static final String PROCESS_SQL_DELAY = "ProcessSqlDelay";
    public static final String PROCESS_TIME_WINDOW = "ProcessTimeWindow";
    public static final String CRON_TAB = "CronTab";
    public static final String CRON_TIME_ZONE = "CronTimeZone";
    public static final String SOURCE_PROJECT_ID = "SourceProjectID";
    public static final String SOURCE_PROJECT_NAME = "SourceProjectName";
    public static final String DEST_PROJECT_ID = "DestProjectID";
    public static final String DEST_TOPIC_NAME = "DestTopicName";
    public static final String PROCESS_START_TIME = "ProcessStartTime";
    public static final String PROCESS_END_TIME = "ProcessEndTime";
    public static final String CREATE_TIME_STAMP = "CreateTimeStamp";
    public static final String MODIFY_TIME_STAMP = "ModifyTimeStamp";
    public static final String SCHEDULE_SQL_TASK_ID = "ScheduleSqlTaskId";
    public static final String SCHEDULE_SQL_TASK_ID_UPPER = "ScheduleSQLTaskId";

    // Alarm content template constants
    public static final String CREATE_ALARM_CONTENT_TEMPLATE = "/CreateAlarmContentTemplate";
    public static final String MODIFY_ALARM_CONTENT_TEMPLATE = "/ModifyAlarmContentTemplate";
    public static final String NEED_VALID_CONTENT = "NeedValidContent";
    public static final String DING_TALK = "DingTalk";
    public static final String LARK = "Lark";
    public static final String VMS = "Vms";
    public static final String WE_CHAT = "WeChat";
    public static final String TITLE = "Title";
    public static final String SUBJECT = "Subject";
    public static final String LOCALE = "Locale";

    // text_analysis URL paths
    public static final String CREATE_APP_INSTANCE = "/CreateAppInstance";
    public static final String MODIFY_APP_INSTANCE = "/ModifyAppInstance";
    public static final String DELETE_APP_INSTANCE = "/DeleteAppInstance";
    public static final String DESCRIBE_APP_INSTANCES = "/DescribeAppInstances";
    public static final String CREATE_APP_SCENE_META = "/CreateAppSceneMeta";
    public static final String MODIFY_APP_SCENE_META = "/ModifyAppSceneMeta";
    public static final String DELETE_APP_SCENE_META = "/DeleteAppSceneMeta";
    public static final String DESCRIBE_APP_SCENE_METAS = "/DescribeAppSceneMetas";
    public static final String DESCRIBE_APP_SCENE_META = "/DescribeAppSceneMeta";
    public static final String DESCRIBE_SESSION_ANSWER = "/DescribeSessionAnswer";

    // text_analysis JSON / query field names
    public static final String APP_INSTANCE_ID = "InstanceId";
    public static final String APP_INSTANCE_ID_UPPER = "InstanceID";
    public static final String APP_INSTANCE_NAME = "InstanceName";
    public static final String APP_INSTANCE_TYPE = "InstanceType";
    public static final String APP_INSTANCE_INFO = "InstanceInfo";
    public static final String APP_META_TYPE = "APPMetaType";
    public static final String CREATE_APP_META_TYPE = "CreateAPPMetaType";
    public static final String MODIFY_APP_META_TYPE = "ModifyAPPMetaType";
    public static final String DELETE_APP_META_TYPE = "DeleteAPPMetaType";
    public static final String DESCRIBE_APP_META_TYPE = "DescribeAPPMetaType";
    public static final String META_ID_KEY = "Id";
    public static final String META_IDS = "Ids";
    public static final String META_ID_FIELD = "MetaId";
    public static final String META_RECORD = "Record";
    public static final String META_NAME = "Name";
    public static final String PAGE_CONTEXT = "PageContext";
    public static final String CLUSTER_STORE_META = "ClusterStoreMeta";
    public static final String CLUSTERS_INFOS = "ClustersInfos";
    public static final String FEED_BACK_META = "FeedBackMeta";
    public static final String KNOWLEDGE_BINDING_META = "KnowledgeBindingMeta";
    public static final String CLUSTER_STORE_NAME = "ClusterStoreName";
    public static final String CLUSTER_ID = "ClusterId";
    public static final String CLUSTER_PATTERN = "ClusterPattern";
    public static final String SESSION_ID = "SessionId";
    public static final String MESSAGE_ID = "MessageId";
    public static final String FEED_BACK_TYPE = "FeedBackType";
    public static final String AI_ASSISTANT_FEATURE = "AiAssistantFeature";
    public static final String KNOWLEDGE_RESOURCE_ID = "KnowledgeResourceId";
    public static final String KNOWLEDGE_NAME = "KnowledgeName";
    public static final String PROJECT_FIELD = "Project";
    public static final String ENDPOINT = "Endpoint";
    public static final String DESCRIBE_CLUSTER_STORE_META = "DescribeClusterStoreMeta";
    public static final String DESCRIBE_CLUSTER_META = "DescribeClusterMeta";
    public static final String DESCRIBE_SESSION_META = "DescribeSessionMeta";
    public static final String DESCRIBE_SESSION_MESSAGE = "DescribeSessionMessage";
    public static final String DESCRIBE_SESSION_SUGGESTION = "DescribeSessionSuggestion";
    public static final String DESCRIBE_KNOWLEDGE_BINDING = "DescribeKnowledgeBinding";
    public static final String CLUSTER_STORE_ID = "ClusterStoreId";
    public static final String MATCH_JOB_NUMS = "MatchJobNums";
    public static final String PATTERN = "Pattern";
    public static final String JOB_NAME = "JobName";
    public static final String JOB_ID = "JobId";
    public static final String BINDING_ID = "BindingId";
    public static final String CREATED_TIME_STAMP = "CreatedTimeStamp";
    public static final String SESSION_MESSAGE_TYPE = "SessionMessageType";
    public static final String CONVERSATION_MESSAGE_TYPE = "ConversationMessageType";
    public static final String MSG_STATUS = "MsgStatus";
    public static final String MESSAGES = "Messages";
    public static final String PASS_DETECT = "PassDetect";
    public static final String REASONING_CONTENT = "ReasoningContent";
    public static final String MULTI_CONTENT = "MultiContent";
    public static final String TEXT = "Text";
    public static final String SHORT_NAME = "ShortName";
    public static final String TEXT_URI = "TextURI";
    public static final String QUESTION = "Question";
    public static final String QUESTION_ID = "QuestionId";
    public static final String INTENT = "Intent";
    public static final String ENABLE_DEEP_REASONING = "EnableDeepReasoning";
    public static final String ATTACHMENTS = "Attachments";
    public static final String ALARM_CONTENT_PROCESS = "AlarmContentProcess";
    public static final String CONTENT_TYPE = "ContentType";
    public static final String RECEIVER_CHANNEL = "ReceiverChannel";
    public static final String ALARM_CONTENT_PROCESS_TYPE = "AlarmContentProcessType";
    public static final String ALARM_ID_FIELD = "AlarmID";
    public static final String ALARM_NOTIFY_GROUPS_FIELD = "AlarmNotifyGroups";
    public static final String ALARM_RECEIVERS = "AlarmReceivers";
    public static final String ANSWER = "Answer";
    public static final String RSP_MSG_TYPE = "RspMsgType";
    public static final String INTENT_INFO = "IntentInfo";
    public static final String TOOLS = "Tools";
    public static final String RETRIEVAL_INFO = "RetrievalInfo";
    public static final String SUGGESTIONS = "Suggestions";
    public static final String FLOW_STAGE = "FlowStage";
    public static final String EVENT_OFFSET = "EventOffset";
    public static final String DOCUMENTS = "Documents";
    public static final String INPUT_JSON = "InputJson";
    public static final String OUTPUT = "Output";
    public static final String IS_FINISHED = "IsFinished";
    public static final String TOOL_CALL_ID = "ToolCallId";
    public static final String NODE_NAME = "NodeName";
    public static final String NODE_CONTENT = "NodeContent";
    public static final String REASON = "Reason";
}
