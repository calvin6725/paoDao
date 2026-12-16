# 本地主控仲裁原型

`arbiter.js` 是独立纯函数实验，不是完整状态机，也不连接自动精灵、C0 或旧游戏脚本。依据详细设计 §4.1、§8 和本地契约 §3，模拟用户停止、安全失控、死亡/断线、库存变化不明、动作结果不明、结算和时间预算的优先判断。

输入完全由调用方提供：各布尔值必须是本次可信观察，`inventory_result` 为 `NONE`、`SKIPPED_NO_CHANGE`、`VERIFIED_CHANGE` 或 `UNCERTAIN_AFTER_CHANGE`，`time_budget` 为 `SUFFICIENT`、`INSUFFICIENT` 或 `UNKNOWN`。缺字段、类型错误和未知枚举停止。此函数不能证明输入新鲜、动作完成或触点真的释放；正常返回 `CONTINUE_REVIEW` 不是执行授权，`REQUEST_EARLY_EXTRACT` 也只是待审建议，不会执行撤离。任何库存变化不明或动作结果不明均保守停止，即使同时出现结算画面；其他结算只要求进一步核验，不标记成功。

实际提前撤离仍需停止当前任务、作废旧调度、验证可靠锚点及出口；这里没有实现这些机制。停止结果不会实际停止脚本或释放触点，不具备锁存、并发仲裁、重启恢复或设备校验。F4/C0 门槛未通过前不得接入游戏控制。

运行本地测试：

```sh
node --test 三角洲跑刀自动化_采集/controller_sandbox/arbiter.test.cjs
```

## 单局状态模型

`session.js` 是另一个独立的本地模拟：按 PRECHECK → SESSION_INIT → PREMATCH_CHECK → READY → WAIT_SPAWN → IDENTIFY → ROUTE → VERIFY_RESULT → DONE 模拟单局流程；每次只接受一个片段调度，拒绝重复 ID、错配/未确认结果，并在 STOP/FAULT 后锁定 SAFE_STOP。状态不可变更新，仅在当前内存内记录已用 ID，不支持跨重启恢复。`verified`、`confirmed` 等都是测试输入，不是实际识别证据；ROUTE_FINISHED 也不代表实际撤离成功，仍需结果核验。这个模型不处理完整搜刮、背包、路线、时间仲裁或硬件急停，未与仲裁器或设备集成，不能用于对局。

测试：`node --test 三角洲跑刀自动化_采集/controller_sandbox/*.test.cjs`。
