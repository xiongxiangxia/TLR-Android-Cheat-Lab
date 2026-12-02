# Auto Training 自动练级

适用于 v124。回到[完整功能手册](FEATURES.md)或[日志采集](INSTALL.md#抓取日志)。

## 使用方式

在 Cheats 打开 **Auto Training (Test)**，进战斗后由游戏照常生成指令。程序在轮到你选指令时，从游戏当前给出的选项里选一个，逐队提交。它会读取角色当前允许使用的招式，按照你的技能开关、装备、持法和队伍编成练习。关闭开关后，交还给手动操作。开启时设备前台保持屏幕常亮，锁屏后 Android 仍可能暂停游戏。

推荐先在 Stats 确认要练的技能，再在游戏的 Check Arts 中启用它们。Mystic Seal 下可以靠普通攻击延长战斗。其他阵型的普攻有伤害，也计入估算。Auto Training 使用当前可选指令，角色的实际动作仍由游戏在执行时结算。

## 每次选招的流程

1. **核对指令页面。** 游戏把本次指令窗口、目标和请求编号交给后台读取。程序解析每个可用选项，找到队伍和该选项下各人的计划动作，再核对招式已习得并且允许使用。提交前再次检查战斗编号和窗口，防止把旧选项交给新回合。
2. **判断哪些动作能练。** 武技 I–IV 算练习。V 仍可能继续练方向经验，判定使用游戏的 Swift／Peerless 阈值。角色缺当前武器和持法下可习得的最高普通武技时，已满的入门武技也有解锁价值。最高阶武技从游戏招式表及武器要求推导。法术、道具技按已习得招式的 I–IV 判定，复活技能的成长单独计分。
3. **检查伤亡。** 整队倒下时优先选复活。个别成员倒下时，会结合存活队数、剩余血量、累计倒下人次和收尾紧迫度决定。可正常练级的复活招会在复活候选里加分。队伍较少或大量队伍低血时，包含治疗的指令也可优先。来宾不作为 Java 选招时的单独复活目标，倒下人次仍采用原生战斗计数。
4. **估计能否在 30 回合内收尾。** 程序把敌方剩余 HP 除以剩余回合数作为输出预算，并参考前一回合的可选输出上限及已经观测到的实际掉血。预算达到估算输出能力的 70% 或只剩最后一回合时，进入追伤害评分。回合数是估算目标，实际输出、复活和战况变化都会影响结果。
5. **在预算内选指令。** 常规情况下，带练级动作的指令加分，只有一个人行动的练级指令额外加分，夹带无关动作和超出伤害预算会扣分。练满的队伍通常倾向于普攻或低输出。25 人次以前、且无需赶进度时，程序会把预算再压低 15%。接近提前击杀时，对高输出指令再扣分。

### 伤害与复活如何取舍

首轮估伤用战斗面板中的物理／魔法攻击、招式威力及目标存活成员的平均防御。Mystic Seal 对应阵型里的普通攻击按零输出估算。后续用敌方实际掉血与已提交指令的估伤之比校准。校准样本限在 0.1–10.0，后续按旧值 75%、新样本 25% 平滑。多段攻击、士气、实际换招和 QTE 造成的差异，会部分反映在实际掉血里。

追伤害时，估伤权重高于练级，因此即使两条指令的伤害估计很接近，也可能选中没有练级动作的那条。复活和应急治疗仍优先。若预计接近收尾且有人倒下，程序会保留一个约 3 回合的复活等待窗口。紧迫时会缩短这种让步。

### 候选指令评分细节

以下数字是 v124 代码中的评分权重，用来比较同一次菜单中的选项，不是伤害或经验百分比。候选相同时保留先出现的选项。

1. **需要复活且候选包含复活**，通常得分为 1,000,000，加上每个可练复活动作 60,000 和每个复活动作 8,000。收尾等待复活期间改为 1,000,000 + 复活动作数 × 8,000 − 估伤。
2. **需要应急治疗且候选包含治疗**，得分为 100,000 + 治疗动作数 × 2,000 − 估伤。需要复活的候选优先于应急治疗。
3. **等待复活但该候选没有复活**，得分为 −8 × 估伤 − 攻击人数，倾向减少输出。
4. **需要赶进度**，得分为 20 × 估伤 + 12 × 练习动作数 − 复活动作数 − 治疗动作数。这里的练习动作数是 `train + unlock`。例如估伤差 1 点会带来 20 分，而多一个练习动作带来 12 分，因此可能为了极小的估伤差放弃练级招。
5. **普通练级阶段**，至少有一个练习动作时先加 650 分，只有一个人行动再加 180 分，每个练习动作加 65 分，每个非练习动作扣 55 分。没有练习动作且攻击均为普攻时加 100 分。然后按预计伤害、预算超额、攻击人数、提前击杀风险、复活及治疗动作扣分。

普通评分的伤害扣分分别为 `min(300, 90 × 预计伤害 / max(1, 预算))` 和 `min(600, 150 × max(0, 预计伤害 − 预算) / max(1, 预算))`。每名攻击者扣 8 分。估计伤害达到当前敌方 HP 的 85%、且剩余超过 2 回合时，再扣 1,300 分。每个复活动作扣 30 分，每个治疗动作扣 20 分。最终取分数最高的候选。

### 实际估算的边界

- **预计伤害**使用本回合已提交队伍的估伤，加上当前候选的估伤，再乘历史修正系数。重新考虑同一队伍时会先减去该队先前提交值，避免重复计算。
- **每回合输出能力**取上一回合各队可用候选中最高估伤的总和，乘修正系数，再与近期实际平均掉血比较，取较大值。复活导致没有出手的回合也会影响实际平均值。
- **目标预算**先用敌方总剩余 HP 除以剩余回合。当前目标是敌方队伍且其 HP 更低时，预算不超过该队伍 HP。累计倒下未满 25 人次时，只在非紧迫状态下把预算乘 0.85。
- **招式完成判断**依赖游戏的招式记录、当前武器、持法及方向阈值。计划动作可能在执行时由游戏重新判断，因此日志里的候选数不等于实际释放次数。
- **伤害校准**从连续回合的敌方 HP 变化取得样本。治疗、敌方编队变化、多段技、QTE 和士气都可能让估计偏差增大，程序不会预知敌方下一招。
- **存活判断**不把来宾作为单独复活目标。即便已有复活候选，也无法从日志保证实际复活成功。最终胜利回合以游戏结算为准。

## 临时敌方降伤

原生伤害路径会在应用伤害时重新检查保护条件。全部存活队伍低于或等于三分之一血量，或已有队伍倒下、只剩一队，或只剩两队且至少一队低血时，可把生效倍率临时压到 **0.1×**。出现连续两回合几乎没有削减敌方血量、同时己方危险的情况，或进入收尾保护时，也可触发暂时保护。它按队伍状态判断。

Enemy 页会反馈临时倍率，开始和恢复时也有提示。手动设定值仍保存为本次运行的基准，保护解除后重新生效。例如原设为 2.0×，保护结束就回到 2.0×。原生战斗开始和结束都会清理自动练级的临时状态。

## 候选异常与日志

- 单个选项解不出合法招式时，该选项不进入正常评分。全都无法评分时，程序可回退到菜单中首个可点选项。没有可点选项就交给手动操作。
- 短暂读数失败时，后台会释放这次读取并重试。请求编号、窗口或战斗状态变化后，过期的结果会丢弃。
- 日志中的 `train` 是指令里的普通练习动作数，`unlock` 是仍可推动武技解锁的已满入门招数，`revive` 和 `heal` 是复活、治疗动作数。复活技能的练习加分在评分中单独处理。
- `atk` 是估伤分，`enemyHP` 是记录时敌方队伍 HP 合计，`KO` 是原生累计倒下人次，`urgent` 表示是否进入追伤害评分，`protection` 表示接近收尾的保护计划。`chosen` 是候选列表索引。日志记录计划指令，无法单凭它确认实际出招、最终 XP 或结算回合。

实现入口包括 Java 侧的[选招与估算](../tlr-ui/AutoTraining.java)、原生[指令提交](../tlr-ui/patch_training_selection.py)及[临时伤害保护](../tlr-ui/patch_training_emergency.py)。

---

# English

Auto Training (Test) selects from the game's current commands for each union. Enable it on Cheats. Check Arts, equipment and party formation determine which actions are available. The screen stays on while the game is in the foreground. The game resolves the actual actions.

## Reading and training

For each command window the trainer reads the request generation, target, candidate commands and planned member actions. It checks that arts are learned and enabled. Before submitting, it rechecks the battle, window, target and generation. An outdated response is discarded.

Combat Arts I–IV count as training. Rank V can still count for Swift or Peerless direction progress. When the highest ordinary Combat Art compatible with the current weapon and wield style is missing, a mastered entry art can also count toward unlocking. Mystic and Item Arts I–IV count as unfinished. Revival-art training is scored separately.

## Survival and pacing

A fallen union makes revival a priority. Individual fallen members are considered alongside living unions, HP, total knockouts and urgency. Emergency healing can take priority. Guest members are not individual revival targets in the Java selector. The native knockout counter still includes them.

The trainer targets a finish within 30 turns. Remaining enemy HP divided by remaining turns gives a damage budget. It compares this budget with the greater of recent observed damage and the previous turn's best available candidate estimates after correction. At 70% of estimated capacity, or with one turn left, it switches to urgent scoring. Before 25 knockouts, the non-urgent budget is reduced by 15%. Actual combat determines the finish.

Estimates use attack, art power and average defense of living target members. Normal attacks in the Mystic Seal formations are estimated at zero. Later turns calibrate from observed HP loss divided by submitted estimated offense. Samples are clamped to 0.1–10.0 and smoothed 75% old and 25% new. The current candidate is combined with other unions' already submitted estimates. The target-union HP can further limit the budget.

## Exact candidate scores

Scores compare candidates in one menu. The first candidate wins a tie. `practice = train + unlock`.

1. If revival is needed and the candidate revives, its normal score is 1,000,000 + 60,000 per trainable revival action + 8,000 per revival. During the finish revival wait it is 1,000,000 + 8,000 per revival − offense.
2. If emergency healing is needed and the candidate heals, its score is 100,000 + 2,000 per healing action − offense. Revival has priority.
3. While waiting to revive, a non-revival candidate scores −8 × offense − number of attackers.
4. Under urgent scoring the score is 20 × offense + 12 × practice − revivals − heals. One point of estimated offense is worth more than one practice action, so close estimates can still favor the untrained command.
5. Otherwise, a candidate with practice starts at 650, adds 180 for exactly one action and 65 per practice action, and subtracts 55 per non-practice action. A candidate without practice gets 100 if its attacks are all normal attacks.

For normal scoring, subtract `min(300, 90 × projected / max(1, budget))`, then `min(600, 150 × max(0, projected − budget) / max(1, budget))`. Subtract 8 per attacker, 30 per revival and 20 per heal. If projected damage reaches 85% of current enemy HP with more than two turns remaining, subtract 1,300. Highest score wins.

## Protection and logging

When every surviving union is at or below one-third HP, one union remains after a union falls, or two remain with at least one low, the native damage path can temporarily apply 0.1× enemy damage. Prolonged danger or finish protection can request it too. The Enemy slider and toast show the effective value. The player's previously selected value returns afterward. The trainer does not predict the enemy's next attack.

Near the end, fallen allies can trigger a revival wait of up to three turns. Urgency may shorten the wait. Failed candidate reads are retried. Candidates that cannot be decoded are skipped, and if none can be scored the first selectable item can be used.

Log fields `train`, `unlock`, `revive` and `heal` count planned actions. `atk` is an estimated offense score, `enemyHP` is combined enemy-union HP, `KO` is the native knockout count, `urgent` is the pacing flag, `protection` is the finish-protection plan, and `chosen` is the selected index. The log records a plan, not confirmed execution or final XP.

Code lives in [AutoTraining.java](../tlr-ui/AutoTraining.java), [patch_training_selection.py](../tlr-ui/patch_training_selection.py) and [patch_training_emergency.py](../tlr-ui/patch_training_emergency.py).
