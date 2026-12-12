-- Membership of a pin is now 1:1: a pin is filed into at most one pinned
-- workspace (the entity maps it as @OneToOne).
--
-- Existing rows could contain a pin filed into several groups. Keep the first
-- membership of each pin by id and drop the rest, then enforce the rule.

DELETE FROM rel_pinnedworkspace_pinneditem
WHERE id NOT IN (
    SELECT MIN(id)
    FROM rel_pinnedworkspace_pinneditem
    GROUP BY pinned_item_id
);

CREATE UNIQUE INDEX rel_pinnedworkspace_pinneditem_pinned_item_id_key
    ON rel_pinnedworkspace_pinneditem (pinned_item_id);
