package net.kazuteru.litert_test.presentation

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import net.kazuteru.litert_test.R
import net.kazuteru.litert_test.databinding.ItemMemoBinding
import net.kazuteru.litert_test.domain.memo.Memo

/**
 * メモの一覧に、メモを1行ずつ表示する。
 * 行の右端のゴミ箱が押されたら、そのメモを [onDelete] に渡す。
 */
class MemoAdapter(
    private val onDelete: (Memo) -> Unit,
) : ListAdapter<MemoListItem, MemoAdapter.ViewHolder>(DIFF_CALLBACK) {

    // 1行分の表示部品を作る
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMemoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val holder = ViewHolder(binding)
        binding.deleteButton.setOnClickListener {
            // 一覧の更新中は位置が決まらないことがあるので、そのときは何もしない
            val position = holder.bindingAdapterPosition
            if (position != RecyclerView.NO_POSITION) onDelete(getItem(position).memo)
        }
        return holder
    }

    // 1行に、メモ本文と作成日時を表示する（検索結果では類似度も添える）
    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val (memo, similarity) = getItem(position)
        val binding = holder.binding
        val date = DateFormat.format(DATE_PATTERN, memo.createdAt)
        binding.contentText.text = memo.content.value
        binding.dateText.text = similarity
            ?.let { binding.root.context.getString(R.string.date_with_similarity, date, it) }
            ?: date
    }

    /** 1行分の表示部品をまとめて持つ。 */
    class ViewHolder(val binding: ItemMemoBinding) : RecyclerView.ViewHolder(binding.root)

    private companion object {
        const val DATE_PATTERN = "yyyy/MM/dd HH:mm"

        // 一覧を新しいリストに差し替えたとき、変わった行だけを描き直すための比べ方
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<MemoListItem>() {
            // 同じメモの行かどうか（IDで判断する）
            override fun areItemsTheSame(oldItem: MemoListItem, newItem: MemoListItem) =
                oldItem.memo.id == newItem.memo.id

            // 表示する内容まで同じかどうか
            override fun areContentsTheSame(oldItem: MemoListItem, newItem: MemoListItem) =
                oldItem == newItem
        }
    }
}
