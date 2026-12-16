import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../data.dart';

/// One child's phone: usage per app for a day, plus all controls.
class DeviceScreen extends StatefulWidget {
  const DeviceScreen({super.key, required this.deviceId, required this.name});
  final String deviceId;
  final String name;

  @override
  State<DeviceScreen> createState() => _DeviceScreenState();
}

class _DeviceScreenState extends State<DeviceScreen> {
  DateTime _day = DateTime.now();

  String get id => widget.deviceId;

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(widget.name),
          bottom: const TabBar(tabs: [
            Tab(icon: Icon(Icons.bar_chart), text: 'ഉപയോഗം'),
            Tab(icon: Icon(Icons.tune), text: 'നിയന്ത്രണം'),
          ]),
        ),
        // Policy is needed by both tabs, so listen once here.
        body: StreamBuilder(
          stream: Db.policy(id).snapshots(),
          builder: (context, polSnap) {
            final policy = polSnap.data?.data() ?? {};
            return TabBarView(children: [
              _usageTab(policy),
              _controlsTab(policy),
            ]);
          },
        ),
      ),
    );
  }

  // ---------------- Usage tab ----------------

  Widget _usageTab(Map<String, dynamic> policy) {
    final isToday = Db.dayKey(_day) == Db.dayKey(DateTime.now());
    return Column(children: [
      Row(mainAxisAlignment: MainAxisAlignment.center, children: [
        IconButton(
          icon: const Icon(Icons.chevron_left),
          onPressed: () => setState(() => _day = _day.subtract(const Duration(days: 1))),
        ),
        Text(isToday ? 'ഇന്ന്' : DateFormat('EEE, d MMM').format(_day),
            style: Theme.of(context).textTheme.titleMedium),
        IconButton(
          icon: const Icon(Icons.chevron_right),
          onPressed: isToday ? null : () => setState(() => _day = _day.add(const Duration(days: 1))),
        ),
      ]),
      Expanded(
        child: StreamBuilder(
          stream: Db.usage(id, _day).snapshots(),
          builder: (context, snap) {
            final data = snap.data?.data();
            if (data == null) {
              return const Center(child: Text('ഈ ദിവസത്തെ data ഇല്ല'));
            }
            final apps = List<Map<String, dynamic>>.from(data['apps'] ?? []);
            final total = data['totalMinutes'] ?? 0;
            final maxMin = apps.isEmpty ? 1 : (apps.first['minutes'] as num).clamp(1, 1 << 30);
            final limits = Map<String, dynamic>.from(policy['limits'] ?? {});
            final blocked = List<String>.from(policy['blocked'] ?? []);
            return ListView(children: [
              ListTile(
                title: const Text('ആകെ screen time'),
                trailing: Text(formatMinutes(total),
                    style: Theme.of(context).textTheme.titleLarge),
              ),
              const Divider(),
              for (final a in apps)
                _UsageRow(
                  label: a['label'] ?? a['pkg'],
                  minutes: a['minutes'] ?? 0,
                  fraction: (a['minutes'] as num) / maxMin,
                  limit: limits[a['pkg']] as num?,
                  blocked: blocked.contains(a['pkg']),
                  onTap: () => _editApp(a['pkg'], a['label'] ?? a['pkg'], policy),
                ),
            ]);
          },
        ),
      ),
    ]);
  }

  // ---------------- Controls tab ----------------

  Widget _controlsTab(Map<String, dynamic> policy) {
    final paused = policy['paused'] == true;
    final bedtime = Map<String, dynamic>.from(policy['bedtime'] ?? {});
    final bedOn = bedtime['enabled'] == true;
    final start = bedtime['start'] ?? '21:30';
    final end = bedtime['end'] ?? '06:30';
    final limits = Map<String, dynamic>.from(policy['limits'] ?? {});
    final blocked = List<String>.from(policy['blocked'] ?? []);

    return ListView(children: [
      SwitchListTile(
        secondary: const Icon(Icons.pause_circle),
        title: const Text('ഫോൺ ഇപ്പോൾ pause ചെയ്യുക'),
        subtitle: const Text('Call, SMS ഒഴികെ എല്ലാ app-കളും lock ആകും'),
        value: paused,
        onChanged: (v) => Db.setPaused(id, v),
      ),
      SwitchListTile(
        secondary: const Icon(Icons.bedtime),
        title: const Text('Bedtime'),
        subtitle: Text('$start മുതൽ $end വരെ'),
        value: bedOn,
        onChanged: (v) => Db.setBedtime(id, v, start, end),
      ),
      ListTile(
        leading: const SizedBox(),
        title: const Text('Bedtime സമയം മാറ്റുക'),
        onTap: () async {
          final s = await _pickTime(start, 'Bedtime തുടങ്ങുന്നത്');
          if (s == null) return;
          final e = await _pickTime(end, 'Bedtime കഴിയുന്നത്');
          if (e == null) return;
          await Db.setBedtime(id, bedOn, s, e);
        },
      ),
      const Divider(),
      ListTile(
        leading: const Icon(Icons.apps),
        title: const Text('Installed apps: limit / block'),
        subtitle: Text('${limits.length} limits, ${blocked.length} blocked'),
        onTap: () => _showInstalledApps(policy),
      ),
      const Divider(),
      ListTile(
        leading: const Icon(Icons.delete_forever, color: Colors.red),
        title: const Text('ഈ ഫോണിൽ നിന്ന് Family Guard നീക്കുക'),
        subtitle: const Text('എല്ലാ നിയന്ത്രണങ്ങളും മാറ്റും, Device Owner ഒഴിവാക്കും'),
        onTap: () async {
          final ok = await showDialog<bool>(
            context: context,
            builder: (c) => AlertDialog(
              title: const Text('ഉറപ്പാണോ?'),
              content: const Text(
                  'ഇതിനുശേഷം കുട്ടിയുടെ ഫോണിൽ നിന്ന് app uninstall ചെയ്യാൻ പറ്റും.'),
              actions: [
                TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('വേണ്ട')),
                FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('നീക്കുക')),
              ],
            ),
          );
          if (ok == true) await Db.releaseDevice(id);
        },
      ),
    ]);
  }

  Future<String?> _pickTime(String current, String help) async {
    final p = current.split(':');
    final t = await showTimePicker(
      context: context,
      helpText: help,
      initialTime: TimeOfDay(hour: int.parse(p[0]), minute: int.parse(p[1])),
    );
    if (t == null) return null;
    return '${t.hour.toString().padLeft(2, '0')}:${t.minute.toString().padLeft(2, '0')}';
  }

  Future<void> _showInstalledApps(Map<String, dynamic> policy) async {
    final snap = await Db.installedApps(id).get();
    final apps = List<Map<String, dynamic>>.from(snap.data()?['installed'] ?? []);
    if (!mounted) return;
    await Navigator.push(
      context,
      MaterialPageRoute(
        builder: (_) => Scaffold(
          appBar: AppBar(title: const Text('Installed apps')),
          body: StreamBuilder(
            stream: Db.policy(id).snapshots(),
            builder: (context, s) {
              final pol = s.data?.data() ?? policy;
              final limits = Map<String, dynamic>.from(pol['limits'] ?? {});
              final blocked = List<String>.from(pol['blocked'] ?? []);
              if (apps.isEmpty) {
                return const Center(child: Text('App list ഇതുവരെ വന്നിട്ടില്ല'));
              }
              return ListView(children: [
                for (final a in apps)
                  ListTile(
                    title: Text(a['label'] ?? a['pkg']),
                    subtitle: Text(blocked.contains(a['pkg'])
                        ? '⛔ Blocked'
                        : limits[a['pkg']] != null
                            ? '⏱ ${formatMinutes(limits[a['pkg']])} / ദിവസം'
                            : 'പരിധിയില്ല'),
                    onTap: () => _editApp(a['pkg'], a['label'] ?? a['pkg'], pol),
                  ),
              ]);
            },
          ),
        ),
      ),
    );
  }

  /// Bottom sheet to set a daily limit or block for one app.
  Future<void> _editApp(String pkg, String label, Map<String, dynamic> policy) async {
    final limits = Map<String, dynamic>.from(policy['limits'] ?? {});
    final blocked = List<String>.from(policy['blocked'] ?? []).contains(pkg);
    final current = limits[pkg] as num?;
    const options = [15, 30, 45, 60, 90, 120, 180];

    await showModalBottomSheet(
      context: context,
      builder: (c) => SafeArea(
        child: ListView(shrinkWrap: true, children: [
          ListTile(title: Text(label, style: Theme.of(c).textTheme.titleLarge)),
          SwitchListTile(
            title: const Text('പൂർണ്ണമായി block ചെയ്യുക'),
            value: blocked,
            onChanged: (v) { Db.setBlocked(id, pkg, v); Navigator.pop(c); },
          ),
          const Padding(
            padding: EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: Text('ദിവസേനയുള്ള സമയ പരിധി'),
          ),
          Padding(
            padding: const EdgeInsets.all(12),
            child: Wrap(spacing: 8, runSpacing: 8, children: [
              ChoiceChip(
                label: const Text('പരിധിയില്ല'),
                selected: current == null,
                onSelected: (_) { Db.setLimit(id, pkg, null); Navigator.pop(c); },
              ),
              for (final m in options)
                ChoiceChip(
                  label: Text(formatMinutes(m)),
                  selected: current == m,
                  onSelected: (_) { Db.setLimit(id, pkg, m); Navigator.pop(c); },
                ),
            ]),
          ),
        ]),
      ),
    );
  }
}

class _UsageRow extends StatelessWidget {
  const _UsageRow({
    required this.label,
    required this.minutes,
    required this.fraction,
    required this.limit,
    required this.blocked,
    required this.onTap,
  });
  final String label;
  final num minutes;
  final num fraction;
  final num? limit;
  final bool blocked;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final over = limit != null && minutes >= limit!;
    return ListTile(
      onTap: onTap,
      title: Row(children: [
        Expanded(child: Text(label)),
        Text(formatMinutes(minutes)),
      ]),
      subtitle: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const SizedBox(height: 4),
        LinearProgressIndicator(
          value: fraction.toDouble().clamp(0, 1),
          color: over || blocked ? Colors.red : null,
        ),
        if (blocked) const Text('⛔ Blocked'),
        if (!blocked && limit != null)
          Text('പരിധി ${formatMinutes(limit!)}${over ? ' (കഴിഞ്ഞു, lock ചെയ്തു)' : ''}'),
      ]),
    );
  }
}
